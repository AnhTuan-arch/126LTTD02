@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.order

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.CountDownTimer
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.bumptech.glide.Glide
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.AssemblyOption
import com.example.applinhkiendientu.data.model.Order
import com.example.applinhkiendientu.data.model.OrderStatus
import com.example.applinhkiendientu.data.model.UserRole
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.databinding.ActivityOrderPortalBinding
import com.example.applinhkiendientu.ui.widget.CalendarScheduleView
import com.example.applinhkiendientu.ui.widget.QrCodeCanvasView
import com.example.applinhkiendientu.ui.widget.RevenueChartView
import com.example.applinhkiendientu.util.AdminDashboardHelper
import com.example.applinhkiendientu.util.CategoryUi
import com.example.applinhkiendientu.util.CheckoutFlowHelper
import com.example.applinhkiendientu.util.Formatters
import com.example.applinhkiendientu.util.LucianUiEffects
import com.example.applinhkiendientu.util.QuoteImageExporter
import com.example.applinhkiendientu.util.StyledSheetHelper
import com.example.applinhkiendientu.util.ZaloContactHelper
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/**
 * Màn hình Chuyên biệt Quản lý Đơn hàng, Đặt hàng 2 bước & Thống kê Doanh thu (OrderPortalActivity).
 * Thay thế hoàn toàn các hộp thoại popup chữ bằng giao diện Thẻ Material 3, Biểu đồ, Hình ảnh linh kiện & Hóa đơn trực quan:
 * - [MODE_ADMIN_STATS]: Trang Thống kê Đơn hàng đã bán & Biểu đồ doanh thu dành cho Main.
 * - [MODE_ORDER_INVOICE]: Trang Chi tiết Hóa đơn Đơn hàng (có hình ảnh sản phẩm, link video hướng dẫn, bảng tính phí).
 * - [MODE_CHECKOUT]: Trang Đặt hàng & Xác nhận Toàn bộ Thông tin Đơn hàng (chọn Nguyên Box 0đ kèm Video HD hoặc Shop lắp +250.000đ).
 */
class OrderPortalActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOrderPortalBinding
    private var currentMode: String = MODE_ADMIN_STATS
    private var currentOrderId: String = ""

    // Trạng thái dành cho MODE_CHECKOUT
    private var selectedAssemblyOption: AssemblyOption = AssemblyOption.UNBOXED_SELF_BUILD
    private var checkoutAddress: String = "25 Nguyễn Văn Cừ, P. Chợ Quán, TP. Hồ Chí Minh"
    private var checkoutPaymentMethod: String = "COD"
    private var checkoutScheduledDate: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CartRepository.initPreferences(applicationContext)
        enableEdgeToEdge()

        binding = ActivityOrderPortalBinding.inflate(layoutInflater)
        setContentView(binding.root)

        currentMode = intent.getStringExtra(EXTRA_MODE) ?: MODE_ADMIN_STATS
        currentOrderId = intent.getStringExtra(EXTRA_ORDER_ID).orEmpty()
        checkoutAddress = intent.getStringExtra(EXTRA_INITIAL_ADDRESS)
            ?.takeIf { it.isNotBlank() }
            ?: CartRepository.savedAddresses.value.firstOrNull()
            ?: "25 Nguyễn Văn Cừ, P. Chợ Quán, TP. Hồ Chí Minh"
        checkoutPaymentMethod = intent.getStringExtra(EXTRA_INITIAL_PAYMENT)
            ?.takeIf { it.isNotBlank() }
            ?: "COD"
        selectedAssemblyOption = CartRepository.assemblyOption.value

        applyWindowInsets()
        binding.btnPortalBack.setOnClickListener { finish() }

        renderCurrentMode()
    }

    private fun applyWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.portalRoot) { _, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.appBarPortal.updatePadding(top = systemBars.top)
            binding.portalBottomContent.updatePadding(
                bottom = systemBars.bottom + resources.getDimensionPixelSize(R.dimen.bottom_bar_extra_padding)
            )
            insets
        }
    }

    private fun renderCurrentMode() {
        binding.layoutPortalContent.removeAllViews()
        when (currentMode) {
            MODE_ADMIN_STATS -> renderAdminSoldOrdersStatsPage()
            MODE_ORDER_INVOICE -> renderOrderFullInvoicePage()
            MODE_CHECKOUT -> renderCheckoutConfirmationPage()
            else -> renderAdminSoldOrdersStatsPage()
        }
    }

    // =========================================================================
    // 1. TRANG THỐNG KÊ ĐƠN HÀNG ĐÃ BÁN & DOANH THU (MAIN ADMIN)
    // =========================================================================
    private fun renderAdminSoldOrdersStatsPage() {
        binding.tvPortalTitle.text = "📊 Thống kê Đơn hàng đã bán (Main)"
        binding.tvPortalSubtitle.text = "Báo cáo Doanh thu, Phí lắp ráp & Chi tiết từng đơn hàng"

        val allOrders = CartRepository.orders.value
        val soldOrders = allOrders.filter { it.status != OrderStatus.CANCELLED }
        val totalRevenue = soldOrders.sumOf { it.totalAmount }
        val totalAssemblyRevenue = soldOrders.sumOf { it.assemblyFee }
        val totalItemsSold = soldOrders.flatMap { it.items }.sumOf { it.quantity }
        val shopAssembledCount = soldOrders.count { it.assemblyOption == AssemblyOption.SHOP_ASSEMBLED }
        val unboxedCount = soldOrders.count { it.assemblyOption == AssemblyOption.UNBOXED_SELF_BUILD }

        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()

        // 1. Thẻ Hero KPI Dashboard (Slate Navy)
        val heroCard = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (12 * density).toInt()
            }
            radius = 20 * density
            cardElevation = 4 * density
            strokeWidth = (1.5f * density).toInt()
            strokeColor = Color.parseColor("#1E3A8A")
            setCardBackgroundColor(Color.parseColor("#0F172A"))
        }

        val heroBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        val tvBadge = TextView(this).apply {
            text = "📈 ADMIN REVENUE & SOLD ORDERS ANALYTICS"
            textSize = 11f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
        }
        val tvRevenueTitle = TextView(this).apply {
            text = "Tổng doanh thu: ${Formatters.vnd(this@OrderPortalActivity, totalRevenue)}"
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#34D399"))
            setPadding(0, (6 * density).toInt(), 0, (10 * density).toInt())
        }
        heroBox.addView(tvBadge)
        heroBox.addView(tvRevenueTitle)

        // Lưới 2x2 KPI nhỏ trong Hero Card
        val row1 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (8 * density).toInt()
            }
        }
        row1.addView(createKpiMiniCard("📦 Tổng đơn đã bán", "${soldOrders.size} đơn hàng", "$totalItemsSold linh kiện xuất kho", "#60A5FA", 0))
        row1.addView(createKpiMiniCard("🔧 Đơn Shop lắp sẵn", "$shopAssembledCount đơn", "Thu phí lắp: ${Formatters.vnd(this, totalAssemblyRevenue)}", "#FBBF24", (8 * density).toInt()))

        val row2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val completedCount = soldOrders.count { it.status == OrderStatus.COMPLETED }
        row2.addView(createKpiMiniCard("📦 Đơn Nguyên Box", "$unboxedCount đơn", "Khách tự lắp qua Video HD", "#34D399", 0))
        row2.addView(createKpiMiniCard("✅ Tiến độ xử lý", "$completedCount hoàn thành", "${soldOrders.size - completedCount} đơn đang xử lý/giao", "#A78BFA", (8 * density).toInt()))

        heroBox.addView(row1)
        heroBox.addView(row2)
        heroCard.addView(heroBox)
        binding.layoutPortalContent.addView(heroCard)

        // 2. Thẻ Biểu đồ Doanh thu Tương tác (Cột / Đường / Tròn + 7N / 30N + Chạm từng ngày)
        val snap = AdminDashboardHelper.buildSnapshot(this, CartRepository.products.value, allOrders)
        val chartCard = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (14 * density).toInt()
            }
            radius = 18 * density
            cardElevation = 2 * density
            strokeWidth = (1 * density).toInt()
            strokeColor = ContextCompat.getColor(this@OrderPortalActivity, R.color.outline_soft)
            setCardBackgroundColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.surface_card))
        }
        val chartBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * density).toInt(), pad, (12 * density).toInt())
        }
        val tvChartHeader = TextView(this).apply {
            text = "📊 BIỂU ĐỒ DOANH THU TƯƠNG TÁC (CHẠM CỘT / ĐIỂM NGÀY ĐỂ XEM ĐƠN)"
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.brand_primary))
        }

        // Thanh chuyển kiểu biểu đồ (Cột | Đường | Tròn | 7N | 30N)
        val switcherRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (8 * density).toInt()
            }
        }

        val chartView = RevenueChartView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (160 * density).toInt()
            ).apply {
                topMargin = (8 * density).toInt()
            }
            setChartData(snap.sevenDayPoints, snap.thirtyDayPoints, snap.categorySlices, preserveSelection = false)
        }

        val tvSelectedDayInfo = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (8 * density).toInt()
            }
            setBackgroundResource(R.drawable.bg_kpi_tile)
            val p = (10 * density).toInt()
            setPadding(p, p, p, p)
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.text_primary))
            setLineSpacing(2.5f * density, 1.04f)
            isClickable = true
            isFocusable = true
        }

        fun updateDayBox(pt: RevenueChartView.DayPoint) {
            val vnd = Formatters.vnd(this, (pt.millionVnd * 1_000_000L).toLong())
            tvSelectedDayInfo.text =
                "📅 ${pt.fullDateLabel} · Doanh thu: $vnd (${pt.orderCount} đơn)\n" +
                    "🏆 Bán chạy: ${pt.topProduct}\n" +
                    pt.orderSummaries.take(2).joinToString("\n") { "• $it" }
            tvSelectedDayInfo.setOnClickListener {
                AdminDashboardHelper.showDayDetailBottomSheet(this, pt, allOrders) { finish() }
            }
        }

        chartView.onDaySelected = { pt -> updateDayBox(pt) }
        chartView.onSliceSelected = { slice ->
            val pct = kotlin.math.round(slice.percent).toInt()
            tvSelectedDayInfo.text =
                "🧩 Danh mục ${slice.label}: ${Formatters.vnd(this, slice.amountVnd)} ($pct% tổng doanh thu)"
        }
        chartView.getSelectedDayPoint()?.let { updateDayBox(it) }

        val modeLabels = listOf(
            "Cột" to { chartView.setChartMode(RevenueChartView.ChartMode.BAR) },
            "Đường" to { chartView.setChartMode(RevenueChartView.ChartMode.LINE) },
            "Tròn" to { chartView.setChartMode(RevenueChartView.ChartMode.DONUT) },
            "7N" to { chartView.setChartMode(RevenueChartView.ChartMode.BAR); chartView.setTimeRange(RevenueChartView.TimeRange.DAYS_7) },
            "30N" to { chartView.setChartMode(RevenueChartView.ChartMode.LINE); chartView.setTimeRange(RevenueChartView.TimeRange.DAYS_30) }
        )
        val pillViews = mutableListOf<TextView>()
        modeLabels.forEachIndexed { idx, (lbl, act) ->
            val pill = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, (32 * density).toInt(), 1f).apply {
                    if (idx > 0) marginStart = (4 * density).toInt()
                }
                gravity = Gravity.CENTER
                text = lbl
                textSize = 11f
                maxLines = 1
                setTypeface(typeface, Typeface.BOLD)
                setBackgroundResource(if (idx == 0) R.drawable.bg_auth_tab_selected else R.drawable.bg_auth_tab_unselected)
                setTextColor(
                    ContextCompat.getColor(
                        this@OrderPortalActivity,
                        if (idx == 0) R.color.brand_on_primary else R.color.text_secondary
                    )
                )
                setOnClickListener {
                    pillViews.forEachIndexed { j, other ->
                        val on = j == idx
                        other.setBackgroundResource(if (on) R.drawable.bg_auth_tab_selected else R.drawable.bg_auth_tab_unselected)
                        other.setTextColor(
                            ContextCompat.getColor(
                                this@OrderPortalActivity,
                                if (on) R.color.brand_on_primary else R.color.text_secondary
                            )
                        )
                    }
                    act()
                }
            }
            pillViews += pill
            switcherRow.addView(pill)
        }

        chartBox.addView(tvChartHeader)
        chartBox.addView(switcherRow)
        chartBox.addView(chartView)
        chartBox.addView(tvSelectedDayInfo)
        chartCard.addView(chartBox)
        binding.layoutPortalContent.addView(chartCard)

        // 3. Tiêu đề danh sách đơn đã bán
        val tvListTitle = TextView(this).apply {
            text = "🧾 DANH SÁCH CHI TIẾT ĐƠN HÀNG ĐÃ BÁN (${soldOrders.size} ĐƠN)"
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.text_primary))
            setPadding((4 * density).toInt(), 0, 0, (8 * density).toInt())
        }
        binding.layoutPortalContent.addView(tvListTitle)

        // 4. Các thẻ đơn hàng trực quan
        soldOrders.forEachIndexed { idx, order ->
            binding.layoutPortalContent.addView(createSoldOrderCard(idx + 1, order))
        }

        // Cấu hình thanh nút dưới cùng
        binding.btnPortalSecondary.text = "Đóng trang"
        binding.btnPortalSecondary.setOnClickListener { finish() }
        binding.btnPortalPrimary.text = "🔄 Làm mới dữ liệu"
        binding.btnPortalPrimary.setOnClickListener {
            renderAdminSoldOrdersStatsPage()
            LucianUiEffects.showStackedToast(
                context = this,
                message = "Đã cập nhật số liệu doanh thu mới nhất!",
                anchorOrRoot = binding.portalRoot
            )
        }
    }

    private fun createKpiMiniCard(
        label: String,
        mainValue: String,
        subValue: String,
        accentHex: String,
        marginStartPx: Int
    ): MaterialCardView {
        val density = resources.displayMetrics.density
        val card = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = marginStartPx
            }
            radius = 14 * density
            cardElevation = 0f
            strokeWidth = (1 * density).toInt()
            strokeColor = Color.parseColor("#1E293B")
            setCardBackgroundColor(Color.parseColor("#1E293B"))
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (10 * density).toInt()
            setPadding(p, p, p, p)
        }
        val tvLabel = TextView(this).apply {
            text = label
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
        }
        val tvMain = TextView(this).apply {
            text = mainValue
            textSize = 14.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor(accentHex))
            setPadding(0, (2 * density).toInt(), 0, (2 * density).toInt())
        }
        val tvSub = TextView(this).apply {
            text = subValue
            textSize = 10.5f
            setTextColor(Color.parseColor("#CBD5E1"))
        }
        box.addView(tvLabel)
        box.addView(tvMain)
        box.addView(tvSub)
        card.addView(box)
        return card
    }

    private fun createSoldOrderCard(index: Int, order: Order): MaterialCardView {
        val density = resources.displayMetrics.density
        val pad = (14 * density).toInt()

        val card = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (12 * density).toInt()
            }
            radius = 18 * density
            cardElevation = 2 * density
            strokeWidth = (1.2f * density).toInt()
            strokeColor = ContextCompat.getColor(this@OrderPortalActivity, R.color.outline_soft)
            setCardBackgroundColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.surface_card))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                openInvoiceForOrder(order.id)
            }
        }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        // Hàng 1: Mã đơn + Trạng thái
        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvOrderCode = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = "#$index · Đơn hàng ${order.id}"
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.text_primary))
        }
        val statusColor = when (order.status) {
            OrderStatus.COMPLETED -> "#059669"
            OrderStatus.SHIPPING -> "#2563EB"
            OrderStatus.PENDING -> "#D97706"
            OrderStatus.RETURN_REQUESTED -> "#DC2626"
            OrderStatus.RETURNED -> "#64748B"
            OrderStatus.CANCELLED -> "#94A3B8"
        }
        val tvStatus = TextView(this).apply {
            text = "● ${order.status.label}"
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor(statusColor))
        }
        topRow.addView(tvOrderCode)
        topRow.addView(tvStatus)
        box.addView(topRow)

        // Hàng 2: Thời gian & Khách hàng
        val tvCustomer = TextView(this).apply {
            text = "👤 KH: ${order.customerName} (${order.customerPhone}) · 🕒 ${order.createdAt}\n📍 Giao tới: ${order.address}"
            textSize = 12.5f
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.text_secondary))
            setPadding(0, (6 * density).toInt(), 0, (6 * density).toInt())
        }
        box.addView(tvCustomer)

        // Hàng 3: Nhãn loại lắp ráp (Nguyên Box vs Shop lắp)
        val isShopAssembled = order.assemblyOption == AssemblyOption.SHOP_ASSEMBLED
        val tvAssemblyBadge = TextView(this).apply {
            text = if (isShopAssembled) {
                "🔧 ${order.assemblyOption.label} (Phí lắp: +${Formatters.vnd(this@OrderPortalActivity, order.assemblyFee)})"
            } else {
                "📦 ${order.assemblyOption.label} (Phí lắp: 0 đ · Kèm Video HD)"
            }
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(
                ContextCompat.getColor(
                    this@OrderPortalActivity,
                    if (isShopAssembled) R.color.warning else R.color.brand_primary
                )
            )
            setPadding(0, 0, 0, (8 * density).toInt())
        }
        box.addView(tvAssemblyBadge)

        // Hàng 4: Danh sách linh kiện rút gọn có ảnh đại diện sản phẩm đầu tiên
        val prodRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.surface_elevated))
            val p = (10 * density).toInt()
            setPadding(p, p, p, p)
        }
        val firstProduct = order.items.firstOrNull()?.product
        if (firstProduct != null) {
            val iv = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams((54 * density).toInt(), (44 * density).toInt()).apply {
                    marginEnd = (10 * density).toInt()
                }
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            val icon = CategoryUi.iconRes(firstProduct.categoryId)
            Glide.with(this).load(firstProduct.image).placeholder(icon).error(icon).into(iv)
            prodRow.addView(iv)
        }

        val tvItems = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = order.items.joinToString("\n") {
                "• ${it.product.name} × ${it.quantity} (${Formatters.vnd(this@OrderPortalActivity, it.lineTotal)})"
            }
            textSize = 12f
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.text_primary))
        }
        prodRow.addView(tvItems)
        box.addView(prodRow)

        // Hàng 5: Tổng tiền & Nút Xem hóa đơn chi tiết
        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (10 * density).toInt(), 0, 0)
        }
        val tvTotal = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = "💰 Tổng thu: ${Formatters.vnd(this@OrderPortalActivity, order.totalAmount)}"
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.brand_primary))
        }
        val btnDetail = MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                (38 * density).toInt()
            )
            text = "📄 Xem Hóa đơn Chi tiết"
            textSize = 11.5f
            cornerRadius = (10 * density).toInt()
            setOnClickListener {
                openInvoiceForOrder(order.id)
            }
        }
        bottomRow.addView(tvTotal)
        bottomRow.addView(btnDetail)
        box.addView(bottomRow)

        card.addView(box)
        return card
    }

    private fun openInvoiceForOrder(orderId: String) {
        currentMode = MODE_ORDER_INVOICE
        currentOrderId = orderId
        renderCurrentMode()
        binding.scrollPortal.post { binding.scrollPortal.fullScroll(View.FOCUS_UP) }
    }

    // =========================================================================
    // 2. TRANG CHI TIẾT HÓA ĐƠN ĐƠN HÀNG (MODE_ORDER_INVOICE)
    // =========================================================================
    private fun renderOrderFullInvoicePage() {
        val order = CartRepository.orders.value.firstOrNull { it.id == currentOrderId }
            ?: CartRepository.orders.value.firstOrNull()

        if (order == null) {
            finish()
            return
        }

        binding.tvPortalTitle.text = "📄 Hóa đơn Đơn hàng ${order.id}"
        binding.tvPortalSubtitle.text = "Trạng thái: ${order.status.label} · Thanh toán: ${order.paymentMethod}"

        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()

        // 1. Thẻ Hero Tóm tắt Hóa đơn (Slate Navy)
        val heroCard = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (12 * density).toInt()
            }
            radius = 20 * density
            cardElevation = 4 * density
            strokeWidth = (1.5f * density).toInt()
            strokeColor = Color.parseColor("#1E3A8A")
            setCardBackgroundColor(Color.parseColor("#0F172A"))
        }
        val heroBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        val tvBadge = TextView(this).apply {
            text = "🧾 OFFICIAL ELECTRONIC INVOICE · PC PARTS VN"
            textSize = 11f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
        }
        val tvOrderHeader = TextView(this).apply {
            text = "Đơn hàng ${order.id} · ${order.status.label}"
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.on_accent_solid))
            setPadding(0, (4 * density).toInt(), 0, (4 * density).toInt())
        }
        val tvOrderMeta = TextView(this).apply {
            val paidNote = if (order.isPaidOnline) " · ✓ Đã thanh toán QR Online" else ""
            text = buildString {
                appendLine("🕒 Thời gian đặt: ${order.createdAt}")
                appendLine("💳 Phương thức thanh toán: ${order.paymentMethod}$paidNote")
                if (order.scheduledDate.isNotBlank()) {
                    appendLine("📅 Lịch hẹn giao / lắp đặt: ${order.scheduledDate}")
                }
                if (order.returnReason.isNotBlank()) {
                    appendLine("⚠ Lý do yêu cầu trả hàng: \"${order.returnReason}\"")
                }
            }.trim()
            textSize = 12.5f
            setTextColor(Color.parseColor("#CBD5E1"))
        }
        val tvHeroTotal = TextView(this).apply {
            text = "Tổng thanh toán: ${Formatters.vnd(this@OrderPortalActivity, order.totalAmount)}"
            textSize = 19f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#34D399"))
            setPadding(0, (8 * density).toInt(), 0, 0)
        }
        heroBox.addView(tvBadge)
        heroBox.addView(tvOrderHeader)
        heroBox.addView(tvOrderMeta)
        heroBox.addView(tvHeroTotal)

        // Hàng nút Lưu Hóa đơn PNG & Nhắn Zalo Shop ngay trên Hero Card
        val heroActionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (12 * density).toInt()
            }
        }

        val btnExportPng = MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, (42 * density).toInt(), 1.15f)
            insetTop = 0
            insetBottom = 0
            maxLines = 1
            text = "🖼 Lưu Hóa đơn PNG"
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            cornerRadius = (12 * density).toInt()
            backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this@OrderPortalActivity, R.color.brand_secondary)
            )
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.on_accent_solid))
            setOnClickListener {
                val res = QuoteImageExporter.exportOrderInvoicePng(this@OrderPortalActivity, order)
                LucianUiEffects.showStackedToast(
                    context = this@OrderPortalActivity,
                    message = if (res.success) "✓ Đã lưu Hóa đơn PNG: ${res.displayPath}" else res.displayPath,
                    anchorOrRoot = binding.portalRoot,
                    isWarning = !res.success
                )
            }
        }
        LucianUiEffects.attachSpringPress(btnExportPng)

        val btnInvoiceZalo = MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, (42 * density).toInt(), 1f).apply {
                marginStart = (8 * density).toInt()
            }
            insetTop = 0
            insetBottom = 0
            maxLines = 1
            text = "💬 Nhắn Zalo Shop"
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            cornerRadius = (12 * density).toInt()
            backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this@OrderPortalActivity, R.color.brand_accent_azure)
            )
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.on_accent_solid))
            setOnClickListener {
                ZaloContactHelper.openShopZalo(this@OrderPortalActivity, binding.portalRoot)
            }
        }
        LucianUiEffects.attachSpringPress(btnInvoiceZalo)

        heroActionsRow.addView(btnExportPng)
        heroActionsRow.addView(btnInvoiceZalo)
        heroBox.addView(heroActionsRow)

        heroCard.addView(heroBox)
        binding.layoutPortalContent.addView(heroCard)

        // 1B. Accordion 1: Tiến trình vận đơn & Bảo hành điện tử (Mặc định thu gọn)
        val timelineText = when (order.status) {
            OrderStatus.PENDING -> "● [1. Đã đặt đơn]  ━━  ◉ [2. Chờ xác nhận & đóng gói]  ──  ○ [3. Đang giao]  ──  ○ [4. Hoàn thành]"
            OrderStatus.SHIPPING -> "● [1. Đã đặt đơn]  ━━  ● [2. Đã xuất kho]  ━━  ◉ [3. Đang giao tận nơi]  ──  ○ [4. Hoàn thành]"
            OrderStatus.COMPLETED -> "● [1. Đã đặt đơn]  ━━  ● [2. Đã xuất kho]  ━━  ● [3. Đã giao hàng]  ━━  ✓ [4. Hoàn thành & Kích hoạt BH]"
            OrderStatus.RETURN_REQUESTED -> "● [1. Đã mua]  ━━  ⚠ [2. Khách gửi yêu cầu trả hàng]  ──  ○ [3. Chờ Kiểm tra & Hoàn tiền]"
            OrderStatus.RETURNED -> "● [1. Đã mua]  ━━  ● [2. Đã tiếp nhận hoàn trả]  ━━  ✓ [3. Đã hoàn tiền & Nhập lại kho]"
            OrderStatus.CANCELLED -> "✕ Đơn hàng này đã hủy (Tồn kho linh kiện đã hoàn lại tự động)"
        }
        val scheduleShort = if (order.scheduledDate.isNotBlank()) " · Hẹn: ${order.scheduledDate}" else ""
        addCollapsibleAccordionCard(
            title = "🚚 Tiến trình vận đơn & Bảo hành điện tử",
            collapsedSummary = "Trạng thái: ${order.status.label}$scheduleShort",
            initiallyExpanded = false
        ) { bodyBox ->
            bodyBox.addView(createAccordionBodyText(
                timelineText +
                    (if (order.scheduledDate.isNotBlank()) "\n📅 Lịch hẹn đã chọn: ${order.scheduledDate}" else "") +
                    "\n🛡 Bảo hành điện tử 36 tháng tự động kích hoạt theo Mã đơn ${order.id}."
            ))
        }

        // 2. Accordion 2: Thông tin khách hàng & Địa chỉ giao nhận (Mặc định thu gọn)
        addCollapsibleAccordionCard(
            title = "👤 Thông tin khách hàng & Địa chỉ giao nhận",
            collapsedSummary = "${order.customerName} · ${order.customerPhone}",
            initiallyExpanded = false
        ) { bodyBox ->
            bodyBox.addView(createAccordionBodyText(
                "• Người nhận: ${order.customerName}\n" +
                    "• Số điện thoại: ${order.customerPhone}\n" +
                    "• Địa chỉ giao hàng: ${order.address}\n" +
                    "• Tra cứu bảo hành điện tử bằng SĐT hoặc Mã đơn ${order.id}."
            ))
        }

        // 3. Accordion 3: Hình thức đóng gói & Lắp ráp đã chọn (Mặc định thu gọn)
        val isUnboxed = order.assemblyOption == AssemblyOption.UNBOXED_SELF_BUILD
        addCollapsibleAccordionCard(
            title = "🛠 Hình thức đóng gói & Lắp ráp đã chọn",
            collapsedSummary = if (isUnboxed) {
                "${order.assemblyOption.label} (0 đ · Kèm Video HD)"
            } else {
                "${order.assemblyOption.label} (+${Formatters.vnd(this, order.assemblyFee)})"
            },
            initiallyExpanded = false
        ) { bodyBox ->
            bodyBox.addView(createAccordionBodyText(
                if (isUnboxed) {
                    "• Phí lắp ráp: 0 đ (Giao hàng nguyên hộp chính hãng mới 100% nguyên seal NSX).\n" +
                        "• 🎬 Link Video hướng dẫn tự lắp PC tại nhà:\n  ${order.assemblyOption.videoGuideUrl}\n" +
                        "• Tóm tắt 6 bước: (1) Lắp CPU Socket -> (2) Lắp Tản nhiệt -> (3) Cắm RAM A2/B2 -> (4) Lắp SSD NVMe -> (5) Đi dây Nguồn PSU -> (6) Cắm VGA."
                } else {
                    "• Phí dịch vụ kỹ thuật Shop lắp ráp: +${Formatters.vnd(this, order.assemblyFee)}\n" +
                        "• Kỹ thuật viên PC Parts lắp ráp hoàn chỉnh, đi dây gọn thẩm mỹ, cài sẵn Driver và kiểm tra nhiệt độ Full-Load trước khi giao."
                }
            ))
            if (isUnboxed) {
                val btnVideo = MaterialButton(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        (42 * density).toInt()
                    ).apply {
                        topMargin = (10 * density).toInt()
                    }
                    text = "🎬 Mở Xem Video Hướng Dẫn Lắp PC"
                    textSize = 12f
                    cornerRadius = (12 * density).toInt()
                    backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(this@OrderPortalActivity, R.color.brand_primary)
                    )
                    setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.brand_on_primary))
                    setOnClickListener {
                        CheckoutFlowHelper.openVideoTutorial(this@OrderPortalActivity)
                    }
                }
                bodyBox.addView(btnVideo)
            }
        }

        // 4. Accordion 4: Chi tiết linh kiện trong đơn (Mặc định thu gọn)
        val totalQty = order.items.sumOf { it.quantity }
        val firstItemName = order.items.firstOrNull()?.product?.name ?: "Linh kiện PC"
        val itemsSummary = if (order.items.size > 1) {
            "$firstItemName và ${order.items.size - 1} linh kiện khác ($totalQty SP)"
        } else {
            "$firstItemName ($totalQty SP)"
        }
        addCollapsibleAccordionCard(
            title = "📦 Chi tiết linh kiện trong đơn ($totalQty sản phẩm)",
            collapsedSummary = itemsSummary,
            initiallyExpanded = false
        ) { bodyBox ->
            order.items.forEachIndexed { idx, item ->
                bodyBox.addView(
                    createHardwareLineItemCard(
                        index = idx + 1,
                        product = item.product,
                        quantity = item.quantity,
                        lineTotal = item.lineTotal
                    )
                )
            }
        }

        // 5. Thẻ Bảng Tính Tổng Thanh Toán Chi Tiết
        addPriceBreakdownCard(
            subtotal = order.subtotal,
            assemblyFee = order.assemblyFee,
            shippingFee = order.shippingFee,
            discount = order.discountAmount,
            total = order.totalAmount,
            paymentMethod = order.paymentMethod
        )

        // Cấu hình thanh nút dưới cùng
        binding.btnPortalSecondary.text = "← Quay lại"
        binding.btnPortalSecondary.setOnClickListener { finish() }

        val role = CartRepository.userRole.value
        val canManageOrder = role == UserRole.MAIN || role == UserRole.STAFF
        if (canManageOrder &&
            order.status != OrderStatus.COMPLETED &&
            order.status != OrderStatus.CANCELLED &&
            order.status != OrderStatus.RETURNED
        ) {
            binding.btnPortalPrimary.text = "⚡ Duyệt bước tiếp theo"
            binding.btnPortalPrimary.setOnClickListener {
                CartRepository.advanceOrderStatus(order.id)
                renderOrderFullInvoicePage()
                LucianUiEffects.showStackedToast(
                    context = this,
                    message = "Đã duyệt cập nhật trạng thái đơn ${order.id}!",
                    anchorOrRoot = binding.portalRoot
                )
            }
        } else {
            binding.btnPortalPrimary.text = "🎬 Xem Video HD Lắp PC"
            binding.btnPortalPrimary.setOnClickListener {
                CheckoutFlowHelper.openVideoTutorial(this)
            }
        }
    }

    // =========================================================================
    // 3. TRANG ĐẶT HÀNG & XÁC NHẬN TOÀN BỘ THÔNG TIN ĐƠN HÀNG (MODE_CHECKOUT)
    // =========================================================================
    private fun renderCheckoutConfirmationPage() {
        if (CartRepository.selectedCartItems.isEmpty() && CartRepository.items.value.isNotEmpty()) {
            CartRepository.selectAllCartItems(true)
        }
        val items = CartRepository.selectedCartItems
        if (items.isEmpty()) {
            finish()
            return
        }

        binding.tvPortalTitle.text = "🛒 Xác nhận Đơn hàng & Thanh toán"
        binding.tvPortalSubtitle.text = "Chọn Nguyên Box (0đ + Video HD) hoặc Shop lắp (+250.000đ)"

        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()

        val user = CartRepository.currentUser.value
        val customerName = user?.fullName ?: "Khách hàng"
        val customerPhone = user?.phone ?: "0901 234 567"
        val subtotal = items.sumOf { it.lineTotal }
        val assemblyFee = selectedAssemblyOption.fee
        val shippingFee = CartRepository.SHIPPING_FEE
        val discount = CartRepository.discountAmount.value
        val finalTotal = (subtotal + assemblyFee + shippingFee - discount).coerceAtLeast(0L)

        // 1. Thẻ Bước 1: Chọn loại đóng gói / lắp ráp (2 thẻ tương tác trực quan)
        val step1Title = TextView(this).apply {
            text = "1️⃣ CHỌN HÌNH THỨC ĐÓNG GÓI / LẮP RÁP"
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.brand_primary))
            setPadding((4 * density).toInt(), 0, 0, (8 * density).toInt())
        }
        binding.layoutPortalContent.addView(step1Title)

        binding.layoutPortalContent.addView(
            createSelectableAssemblyCard(
                option = AssemblyOption.UNBOXED_SELF_BUILD,
                isSelected = selectedAssemblyOption == AssemblyOption.UNBOXED_SELF_BUILD,
                title = "📦 Loại 1: Chỉ giao hàng còn Nguyên Box (Phí lắp: 0 đ)",
                subtitle = "• Giao nguyên hộp mới 100% nguyên seal NSX.\n• 🎬 Tặng kèm Link Video hướng dẫn tự lắp PC 6 bước chi tiết tại nhà.",
                badgeText = "TIẾT KIỆM · KÈM VIDEO HƯỚNG DẪN TỰ LẮP"
            )
        )

        binding.layoutPortalContent.addView(
            createSelectableAssemblyCard(
                option = AssemblyOption.SHOP_ASSEMBLED,
                isSelected = selectedAssemblyOption == AssemblyOption.SHOP_ASSEMBLED,
                title = "🔧 Loại 2: Hàng Shop lắp ráp hoàn chỉnh (+250.000 đ)",
                subtitle = "• Kỹ thuật viên Shop lắp sẵn, đi dây gọn thẩm mỹ, tra keo tản nhiệt.\n• Cài sẵn Windows / Driver & stress-test nhiệt độ ổn định trước khi giao.",
                badgeText = "DỊCH VỤ KỸ THUẬT TRỌN GÓI (+250.000 Đ)"
            )
        )

        // Nếu chọn Nguyên Box -> Hiện Accordion Video hướng dẫn (Mặc định thu gọn)
        if (selectedAssemblyOption == AssemblyOption.UNBOXED_SELF_BUILD) {
            addCollapsibleAccordionCard(
                title = "🎬 Video hướng dẫn tự lắp PC 6 bước đi kèm",
                collapsedSummary = "Tặng kèm video hướng dẫn chi tiết khi nhận hàng nguyên seal",
                initiallyExpanded = false
            ) { bodyBox ->
                bodyBox.addView(createAccordionBodyText(
                    "Link Video: ${AssemblyOption.UNBOXED_SELF_BUILD.videoGuideUrl}\n" +
                        "Gồm 6 bước trực quan: Lắp CPU Socket -> Tra keo & bắt Tản nhiệt -> Cắm RAM Dual-Channel -> Lắp SSD NVMe -> Đi dây Nguồn PSU -> Cắm Card rời VGA."
                ))
                val btnWatch = MaterialButton(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        (40 * density).toInt()
                    ).apply {
                        topMargin = (8 * density).toInt()
                    }
                    text = "▶ Xem Trước Video Hướng Dẫn Lắp Ráp"
                    textSize = 12f
                    cornerRadius = (12 * density).toInt()
                    backgroundTintList = ColorStateList.valueOf(
                        ContextCompat.getColor(this@OrderPortalActivity, R.color.brand_primary)
                    )
                    setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.brand_on_primary))
                    setOnClickListener {
                        CheckoutFlowHelper.openVideoTutorial(this@OrderPortalActivity)
                    }
                }
                bodyBox.addView(btnWatch)
            }
        }

        // 2. Thẻ Bước 2: Thông tin Người nhận, Địa chỉ & Phương thức Thanh toán
        val step2Card = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (12 * density).toInt()
            }
            radius = 18 * density
            cardElevation = 2 * density
            strokeWidth = (1 * density).toInt()
            strokeColor = ContextCompat.getColor(this@OrderPortalActivity, R.color.outline_soft)
            setCardBackgroundColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.surface_card))
        }
        val step2Box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        val tvStep2Badge = TextView(this).apply {
            text = "2️⃣ THÔNG TIN NGƯỜI NHẬN & PHƯƠNG THỨC THANH TOÁN"
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.brand_primary))
        }
        val tvRecipient = TextView(this).apply {
            text = "👤 Người nhận: $customerName · 📞 SĐT: $customerPhone"
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.text_primary))
            setPadding(0, (6 * density).toInt(), 0, (10 * density).toInt())
        }
        step2Box.addView(tvStep2Badge)
        step2Box.addView(tvRecipient)

        val tilAddress = TextInputLayout(
            this,
            null,
            com.google.android.material.R.attr.textInputOutlinedStyle
        ).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (10 * density).toInt()
            }
            hint = "Địa chỉ giao hàng tận nơi"
            val r = 14 * density
            setBoxCornerRadii(r, r, r, r)
        }
        val etAddress = TextInputEditText(tilAddress.context).apply {
            setText(checkoutAddress)
            textSize = 13.5f
        }
        tilAddress.addView(etAddress)
        step2Box.addView(tilAddress)

        // Hàng nút chọn nhanh phương thức thanh toán
        val tvPayLabel = TextView(this).apply {
            text = "Chọn phương thức thanh toán:"
            textSize = 12.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.text_secondary))
            setPadding(0, 0, 0, (6 * density).toInt())
        }
        step2Box.addView(tvPayLabel)

        val payRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        listOf(
            "COD" to "💵 COD",
            "MoMo" to "💜 MoMo QR",
            "VNPay" to "🏦 VNPay QR",
            "VietQR" to "⚡ VietQR"
        ).forEachIndexed { idx, (code, label) ->
            val selected = checkoutPaymentMethod.equals(code, ignoreCase = true)
            val btnPay = MaterialButton(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, (42 * density).toInt(), 1f).apply {
                    if (idx > 0) marginStart = (5 * density).toInt()
                }
                insetTop = 0
                insetBottom = 0
                minWidth = 0
                setPadding(4, 0, 4, 0)
                text = label
                textSize = 10.5f
                setTypeface(typeface, Typeface.BOLD)
                cornerRadius = (12 * density).toInt()
                backgroundTintList = ColorStateList.valueOf(
                    if (selected) ContextCompat.getColor(this@OrderPortalActivity, R.color.brand_primary)
                    else ContextCompat.getColor(this@OrderPortalActivity, R.color.surface_elevated)
                )
                setTextColor(
                    if (selected) ContextCompat.getColor(this@OrderPortalActivity, R.color.brand_on_primary)
                    else ContextCompat.getColor(this@OrderPortalActivity, R.color.text_primary)
                )
                setOnClickListener {
                    checkoutAddress = etAddress.text?.toString()?.trim().orEmpty().ifEmpty { checkoutAddress }
                    checkoutPaymentMethod = code
                    renderCurrentMode()
                }
            }
            payRow.addView(btnPay)
        }
        step2Box.addView(payRow)
        step2Card.addView(step2Box)
        binding.layoutPortalContent.addView(step2Card)

        // 2B. Accordion Lịch chọn Ngày hẹn Giao hàng / Kỹ thuật Lắp ráp (Mặc định thu gọn)
        val calendarView = CalendarScheduleView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        if (checkoutScheduledDate.isBlank()) {
            checkoutScheduledDate = calendarView.getSelectedScheduleText()
        }
        addCollapsibleAccordionCard(
            title = "📅 Lịch hẹn giao hàng & kỹ thuật lắp ráp",
            collapsedSummary = "Dự kiến: $checkoutScheduledDate (Chạm để đổi ngày/giờ)",
            initiallyExpanded = false
        ) { bodyBox, tvSummary ->
            calendarView.onScheduleChanged = { chosen ->
                checkoutScheduledDate = chosen
                tvSummary.text = "Dự kiến: $chosen (Chạm để đổi ngày/giờ)"
            }
            bodyBox.addView(calendarView)
        }

        // 3. Accordion Chi tiết linh kiện trong đơn (Mặc định thu gọn)
        val totalCheckoutQty = items.sumOf { it.quantity }
        val firstName = items.firstOrNull()?.product?.name ?: "Linh kiện PC"
        val checkoutItemsSummary = if (items.size > 1) {
            "$firstName và ${items.size - 1} món khác ($totalCheckoutQty SP)"
        } else {
            "$firstName ($totalCheckoutQty SP)"
        }
        addCollapsibleAccordionCard(
            title = "📦 Chi tiết linh kiện trong đơn ($totalCheckoutQty món)",
            collapsedSummary = checkoutItemsSummary,
            initiallyExpanded = false
        ) { bodyBox ->
            items.forEachIndexed { idx, item ->
                bodyBox.addView(
                    createHardwareLineItemCard(
                        index = idx + 1,
                        product = item.product,
                        quantity = item.quantity,
                        lineTotal = item.lineTotal
                    )
                )
            }
        }

        // 3B. Nút gọn Liên hệ Zalo Shop ngay trên màn hình Đặt hàng
        val btnCheckoutZalo = MaterialButton(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (42 * density).toInt()
            ).apply {
                bottomMargin = (10 * density).toInt()
            }
            insetTop = 0
            insetBottom = 0
            text = "💬 Cần tư vấn gấp trước khi đặt? Nhắn Zalo Shop (${ZaloContactHelper.SHOP_ZALO_PHONE})"
            textSize = 11.5f
            maxLines = 1
            setTypeface(typeface, Typeface.BOLD)
            cornerRadius = (14 * density).toInt()
            backgroundTintList = ColorStateList.valueOf(
                ContextCompat.getColor(this@OrderPortalActivity, R.color.zalo_accent_bg)
            )
            strokeWidth = (1 * density).toInt()
            strokeColor = ColorStateList.valueOf(
                ContextCompat.getColor(this@OrderPortalActivity, R.color.zalo_accent_stroke)
            )
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.zalo_accent_text))
            setOnClickListener {
                ZaloContactHelper.openShopZalo(this@OrderPortalActivity, binding.portalRoot)
            }
        }
        binding.layoutPortalContent.addView(btnCheckoutZalo)

        // 4. Bảng tính Tổng giá tiền chi tiết trước khi thanh toán
        addPriceBreakdownCard(
            subtotal = subtotal,
            assemblyFee = assemblyFee,
            shippingFee = shippingFee,
            discount = discount,
            total = finalTotal,
            paymentMethod = checkoutPaymentMethod
        )

        // Cấu hình thanh nút dưới cùng
        binding.btnPortalSecondary.text = "Hủy / Quay lại"
        binding.btnPortalSecondary.setOnClickListener { finish() }

        val isOnlineQr = !checkoutPaymentMethod.equals("COD", ignoreCase = true)
        binding.btnPortalPrimary.text = if (isOnlineQr) {
            "📲 Quét QR $checkoutPaymentMethod (${Formatters.vnd(this, finalTotal)})"
        } else {
            "✅ Đặt hàng (${Formatters.vnd(this, finalTotal)})"
        }
        binding.btnPortalPrimary.setOnClickListener {
            val finalAddr = etAddress.text?.toString()?.trim().orEmpty().ifEmpty { checkoutAddress }
            checkoutAddress = finalAddr
            val chosenSchedule = calendarView.getSelectedScheduleText().ifBlank { checkoutScheduledDate }
            CartRepository.setAssemblyOption(selectedAssemblyOption)

            if (isOnlineQr) {
                showQrPaymentGatewaySheet(
                    gateway = checkoutPaymentMethod,
                    amount = finalTotal,
                    customerPhone = customerPhone,
                    onPaidSuccess = {
                        completeOrderPlacement(
                            finalAddr = finalAddr,
                            isPaidOnline = true,
                            scheduledDate = chosenSchedule
                        )
                    }
                )
            } else {
                completeOrderPlacement(
                    finalAddr = finalAddr,
                    isPaidOnline = false,
                    scheduledDate = chosenSchedule
                )
            }
        }
    }

    private fun completeOrderPlacement(
        finalAddr: String,
        isPaidOnline: Boolean,
        scheduledDate: String
    ) {
        val createdOrder = CartRepository.placeOrder(
            address = finalAddr,
            paymentMethod = checkoutPaymentMethod,
            assemblyOption = selectedAssemblyOption,
            isPaidOnline = isPaidOnline,
            scheduledDate = scheduledDate
        )
        if (createdOrder != null) {
            CheckoutFlowHelper.notifyOrderPlaced(createdOrder)
            currentMode = MODE_ORDER_INVOICE
            currentOrderId = createdOrder.id
            renderCurrentMode()
            binding.scrollPortal.post { binding.scrollPortal.fullScroll(View.FOCUS_UP) }
            LucianUiEffects.showStackedToast(
                context = this,
                message = "🎉 Đặt hàng thành công mã đơn ${createdOrder.id}!",
                anchorOrRoot = binding.portalRoot
            )
        }
    }

    /**
     * Cổng Thanh toán Quét mã QR Động (MoMo / VNPay / VietQR Napas 247) kèm đồng hồ đếm ngược 5 phút.
     */
    private fun showQrPaymentGatewaySheet(
        gateway: String,
        amount: Long,
        customerPhone: String,
        onPaidSuccess: () -> Unit
    ) {
        var timer: CountDownTimer? = null
        val txRef = "PCP${System.currentTimeMillis() % 1000000}"

        val dialog = StyledSheetHelper.showCustomSheet(
            context = this,
            badgeText = "🔒 SECURE QR PAYMENT GATEWAY · ${gateway.uppercase()}",
            title = "Quét Mã QR Thanh Toán $gateway",
            subtitle = "Số tiền: ${Formatters.vnd(this, amount)} · Mã giao dịch: $txRef",
            positiveText = "✅ Đã quét mã thanh toán thành công",
            negativeText = "Đổi phương thức khác",
            onPositive = {
                timer?.cancel()
                onPaidSuccess()
            }
        ) { container, _ ->
            val d = resources.displayMetrics.density

            val qrBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (12 * d).toInt()
                }
            }

            val qrView = QrCodeCanvasView(this).apply {
                layoutParams = LinearLayout.LayoutParams((228 * d).toInt(), (228 * d).toInt())
                setQrPaymentData(gateway, "$gateway|$txRef|$amount|$customerPhone")
            }
            qrBox.addView(qrView)

            val tvTimer = TextView(this).apply {
                textSize = 12.5f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#D6731E"))
                setPadding(0, (8 * d).toInt(), 0, 0)
            }
            qrBox.addView(tvTimer)
            container.addView(qrBox)

            timer = object : CountDownTimer(5 * 60 * 1000L, 1000L) {
                override fun onTick(millisUntilFinished: Long) {
                    val m = (millisUntilFinished / 1000) / 60
                    val s = (millisUntilFinished / 1000) % 60
                    tvTimer.text = String.format("⏳ Mã QR hết hạn sau: %02d:%02d", m, s)
                }

                override fun onFinish() {
                    tvTimer.text = "⚠ Mã QR đã hết hạn — Vui lòng mở lại để tạo mã mới"
                }
            }.start()

            StyledSheetHelper.addHighlightCard(
                context = this,
                container = container,
                badge = "🏦 THÔNG TIN THỤ HƯỞNG TỰ ĐỘNG KHỚP LỆNH",
                title = "CTY TNHH CONG NGHE PC PARTS VN",
                body = "• Cổng thanh toán : $gateway / Napas 24/7\n" +
                    "• Số tiền chính xác : ${Formatters.vnd(this, amount)}\n" +
                    "• Nội dung tự động  : $txRef ${customerPhone.replace(" ", "")}"
            )
        }

        dialog.setOnDismissListener {
            timer?.cancel()
        }
    }

    private fun createSelectableAssemblyCard(
        option: AssemblyOption,
        isSelected: Boolean,
        title: String,
        subtitle: String,
        badgeText: String
    ): MaterialCardView {
        val density = resources.displayMetrics.density
        val pad = (14 * density).toInt()

        val card = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (10 * density).toInt()
            }
            radius = 18 * density
            cardElevation = if (isSelected) 4 * density else 1 * density
            strokeWidth = ((if (isSelected) 2.2f else 1f) * density).toInt()
            strokeColor = ContextCompat.getColor(
                this@OrderPortalActivity,
                if (isSelected) R.color.brand_primary else R.color.outline_soft
            )
            setCardBackgroundColor(
                ContextCompat.getColor(
                    this@OrderPortalActivity,
                    if (isSelected) R.color.brand_primary_container else R.color.surface_card
                )
            )
            isClickable = true
            isFocusable = true
            setOnClickListener {
                selectedAssemblyOption = option
                CartRepository.setAssemblyOption(option)
                renderCurrentMode()
            }
        }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvBadge = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = badgeText
            textSize = 11f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(
                ContextCompat.getColor(
                    this@OrderPortalActivity,
                    if (isSelected) R.color.brand_on_primary_container else R.color.brand_primary
                )
            )
        }
        val tvState = TextView(this).apply {
            text = if (isSelected) "● ĐANG CHỌN" else "○ Chạm để chọn"
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(
                ContextCompat.getColor(
                    this@OrderPortalActivity,
                    if (isSelected) R.color.success else R.color.text_secondary
                )
            )
        }
        topRow.addView(tvBadge)
        topRow.addView(tvState)

        val tvTitle = TextView(this).apply {
            text = title
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.text_primary))
            setPadding(0, (4 * density).toInt(), 0, (4 * density).toInt())
        }

        val tvSub = TextView(this).apply {
            text = subtitle
            textSize = 12.5f
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.text_secondary))
            setLineSpacing(3 * density, 1.04f)
        }

        box.addView(topRow)
        box.addView(tvTitle)
        box.addView(tvSub)
        card.addView(box)
        return card
    }

    private fun createHardwareLineItemCard(
        index: Int,
        product: com.example.applinhkiendientu.data.model.Product,
        quantity: Int,
        lineTotal: Long
    ): MaterialCardView {
        val density = resources.displayMetrics.density
        val pad = (12 * density).toInt()

        val card = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (8 * density).toInt()
            }
            radius = 16 * density
            cardElevation = 1 * density
            strokeWidth = (1 * density).toInt()
            strokeColor = ContextCompat.getColor(this@OrderPortalActivity, R.color.outline_soft)
            setCardBackgroundColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.surface_card))
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        val iv = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams((64 * density).toInt(), (52 * density).toInt()).apply {
                marginEnd = (12 * density).toInt()
            }
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        val fallbackIcon = CategoryUi.iconRes(product.categoryId)
        Glide.with(this).load(product.image).placeholder(fallbackIcon).error(fallbackIcon).into(iv)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val tvBadge = TextView(this).apply {
            text = "#$index · [${product.categoryId}] Mã SP: ${product.id.uppercase()} · BH ${product.warrantyMonths}T"
            textSize = 10.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.brand_primary))
        }
        val tvName = TextView(this).apply {
            text = product.name
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.text_primary))
            setPadding(0, (2 * density).toInt(), 0, (2 * density).toInt())
        }
        val tvPriceCalc = TextView(this).apply {
            text = "${Formatters.vnd(this@OrderPortalActivity, product.price)} × $quantity = ${Formatters.vnd(this@OrderPortalActivity, lineTotal)}"
            textSize = 13f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.price_highlight))
        }

        col.addView(tvBadge)
        col.addView(tvName)
        col.addView(tvPriceCalc)

        row.addView(iv)
        row.addView(col)
        card.addView(row)
        return card
    }

    /**
     * Tạo thẻ đóng/mở (Expandable / Collapsible Accordion Card) đồng bộ 100% Light / Dark Mode.
     * Mặc định đóng gọn (`initiallyExpanded = false`), chỉ hiện tiêu đề + 1 dòng tóm tắt ngắn + mũi tên xoay mượt.
     */
    private fun addCollapsibleAccordionCard(
        title: String,
        collapsedSummary: String,
        initiallyExpanded: Boolean = false,
        contentBuilder: (LinearLayout) -> Unit
    ): MaterialCardView {
        return addCollapsibleAccordionCard(title, collapsedSummary, initiallyExpanded) { body, _ ->
            contentBuilder(body)
        }
    }

    private fun addCollapsibleAccordionCard(
        title: String,
        collapsedSummary: String,
        initiallyExpanded: Boolean,
        contentBuilder: (LinearLayout, TextView) -> Unit
    ): MaterialCardView {
        val density = resources.displayMetrics.density
        val pad = (14 * density).toInt()

        val card = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (10 * density).toInt()
            }
            radius = 18 * density
            cardElevation = 1.5f * density
            strokeWidth = (1 * density).toInt()
            strokeColor = ContextCompat.getColor(this@OrderPortalActivity, R.color.outline_soft)
            setCardBackgroundColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.surface_card))
        }

        val outerBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * density).toInt(), pad, (12 * density).toInt())
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
        }

        val headerTextCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = (8 * density).toInt()
            }
        }

        val tvTitle = TextView(this).apply {
            text = title
            textSize = 14f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.text_primary))
        }

        val tvSummary = TextView(this).apply {
            text = collapsedSummary
            textSize = 12f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.text_secondary))
            setPadding(0, (2 * density).toInt(), 0, 0)
        }

        headerTextCol.addView(tvTitle)
        headerTextCol.addView(tvSummary)

        val tvArrow = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams((30 * density).toInt(), (30 * density).toInt())
            gravity = Gravity.CENTER
            text = "▼"
            textSize = 12.5f
            setTypeface(typeface, Typeface.BOLD)
            setBackgroundResource(R.drawable.bg_kpi_tile)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.brand_primary))
            rotation = if (initiallyExpanded) 180f else 0f
        }

        headerRow.addView(headerTextCol)
        headerRow.addView(tvArrow)

        val divider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (1 * density).toInt()
            ).apply {
                topMargin = (10 * density).toInt()
                bottomMargin = (10 * density).toInt()
            }
            setBackgroundColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.outline_soft))
            visibility = if (initiallyExpanded) View.VISIBLE else View.GONE
        }

        val bodyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = if (initiallyExpanded) View.VISIBLE else View.GONE
        }
        contentBuilder(bodyContainer, tvSummary)

        var expanded = initiallyExpanded
        headerRow.setOnClickListener {
            expanded = !expanded
            val transition = AutoTransition().apply { duration = 210L }
            TransitionManager.beginDelayedTransition(binding.layoutPortalContent, transition)
            divider.visibility = if (expanded) View.VISIBLE else View.GONE
            bodyContainer.visibility = if (expanded) View.VISIBLE else View.GONE
            tvArrow.animate().rotation(if (expanded) 180f else 0f).setDuration(210L).start()
        }

        outerBox.addView(headerRow)
        outerBox.addView(divider)
        outerBox.addView(bodyContainer)
        card.addView(outerBox)
        binding.layoutPortalContent.addView(card)
        return card
    }

    private fun createAccordionBodyText(textContent: String): TextView {
        val density = resources.displayMetrics.density
        return TextView(this).apply {
            text = textContent
            textSize = 12.5f
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.text_secondary))
            setLineSpacing(3 * density, 1.04f)
        }
    }

    private fun addPriceBreakdownCard(
        subtotal: Long,
        assemblyFee: Long,
        shippingFee: Long,
        discount: Long,
        total: Long,
        paymentMethod: String
    ) {
        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()

        val card = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (4 * density).toInt()
                bottomMargin = (12 * density).toInt()
            }
            radius = 20 * density
            cardElevation = 3 * density
            strokeWidth = (1.5f * density).toInt()
            strokeColor = Color.parseColor("#1E3A8A")
            setCardBackgroundColor(Color.parseColor("#0F172A"))
        }

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        val tvBadge = TextView(this).apply {
            text = "💰 BẢNG TÍNH CHI TIẾT TỔNG GIÁ TIỀN ($paymentMethod)"
            textSize = 11.5f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(0, 0, 0, (8 * density).toInt())
        }
        box.addView(tvBadge)

        box.addView(createPriceRow("• Tạm tính tiền linh kiện:", Formatters.vnd(this, subtotal), "#E2E8F0"))
        box.addView(
            createPriceRow(
                "• Phí dịch vụ kỹ thuật Shop lắp:",
                if (assemblyFee > 0) "+${Formatters.vnd(this, assemblyFee)}" else "0 đ (Nguyên Box)",
                if (assemblyFee > 0) "#FBBF24" else "#34D399"
            )
        )
        box.addView(createPriceRow("• Phí vận chuyển tiêu chuẩn:", "+${Formatters.vnd(this, shippingFee)}", "#E2E8F0"))
        if (discount > 0) {
            box.addView(createPriceRow("• Giảm giá Voucher khuyến mãi:", "-${Formatters.vnd(this, discount)}", "#34D399"))
        }

        val divider = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (1 * density).toInt()
            ).apply {
                topMargin = (10 * density).toInt()
                bottomMargin = (10 * density).toInt()
            }
            setBackgroundColor(Color.parseColor("#334155"))
        }
        box.addView(divider)

        val totalRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvTotalLabel = TextView(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = "TỔNG THANH TOÁN:"
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(this@OrderPortalActivity, R.color.on_accent_solid))
        }
        val tvTotalValue = TextView(this).apply {
            text = Formatters.vnd(this@OrderPortalActivity, total)
            textSize = 19f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(Color.parseColor("#34D399"))
        }
        totalRow.addView(tvTotalLabel)
        totalRow.addView(tvTotalValue)
        box.addView(totalRow)

        card.addView(box)
        binding.layoutPortalContent.addView(card)
    }

    private fun createPriceRow(label: String, value: String, valueColorHex: String): LinearLayout {
        val density = resources.displayMetrics.density
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, (3 * density).toInt(), 0, (3 * density).toInt())
            addView(
                TextView(this@OrderPortalActivity).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    text = label
                    textSize = 13f
                    setTextColor(Color.parseColor("#CBD5E1"))
                }
            )
            addView(
                TextView(this@OrderPortalActivity).apply {
                    text = value
                    textSize = 13.5f
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(Color.parseColor(valueColorHex))
                }
            )
        }
    }

    companion object {
        const val EXTRA_MODE = "extra_portal_mode"
        const val EXTRA_ORDER_ID = "extra_order_id"
        const val EXTRA_INITIAL_ADDRESS = "extra_initial_address"
        const val EXTRA_INITIAL_PAYMENT = "extra_initial_payment"

        const val MODE_ADMIN_STATS = "ADMIN_STATS"
        const val MODE_ORDER_INVOICE = "ORDER_INVOICE"
        const val MODE_CHECKOUT = "CHECKOUT"

        fun createAdminStatsIntent(context: Context): Intent {
            return Intent(context, OrderPortalActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_ADMIN_STATS)
            }
        }

        fun createOrderInvoiceIntent(context: Context, orderId: String): Intent {
            return Intent(context, OrderPortalActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_ORDER_INVOICE)
                putExtra(EXTRA_ORDER_ID, orderId)
            }
        }

        fun createCheckoutIntent(
            context: Context,
            initialAddress: String,
            initialPaymentMethod: String
        ): Intent {
            return Intent(context, OrderPortalActivity::class.java).apply {
                putExtra(EXTRA_MODE, MODE_CHECKOUT)
                putExtra(EXTRA_INITIAL_ADDRESS, initialAddress)
                putExtra(EXTRA_INITIAL_PAYMENT, initialPaymentMethod)
            }
        }
    }
}
