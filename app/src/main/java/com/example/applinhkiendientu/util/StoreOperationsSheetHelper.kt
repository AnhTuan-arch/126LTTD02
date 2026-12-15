@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.util

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.CartItem
import com.example.applinhkiendientu.data.model.Order
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.data.model.UserRole
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.data.repository.CartRepository.QrLookupResult
import com.example.applinhkiendientu.ui.detail.ProductDetailActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textfield.TextInputEditText

/**
 * Tổ hợp các Bảng Nghiệp vụ Nâng cao (theo Báo cáo Đợt 2 & Thiết kế Lucian UX/UI):
 * 1. [showQrScannerSheet]: Máy quét QR / Barcode Laser trực quan (Mục 10.4, 10.13, 10.15).
 * 2. [showMultiItemPosSheet]: Giỏ hàng Bán tại quầy POS đa sản phẩm (Mục 10.15).
 * 3. [showSupplierStockInSheet]: Lập Phiếu Nhập Kho chi tiết theo Nhà cung cấp & Giá vốn (Mục 10.20).
 * 4. [showAccountManagementSheet]: Cấp tài khoản Nhân viên & Khóa/Mở tài khoản (Mục 7 - Main).
 * 5. [showInstallmentSimulatorSheet]: Bảng tính Trả góp 0% số cuộn mượt theo Lucian Prompt #423.
 * 6. [showFlashComboSheet]: Chương trình Flash Sale & Combo Nâng cấp PC tiết kiệm.
 */
object StoreOperationsSheetHelper {

    /**
     * 1. Mở trực tiếp Màn hình Quét Mã Vạch & QR bằng Camera thật (Live Camera2 Preview).
     */
    fun showQrScannerSheet(
        context: Context,
        onFoundWarrantySerial: (String) -> Unit,
        @Suppress("UNUSED_PARAMETER") onMessage: (String) -> Unit
    ) {
        com.example.applinhkiendientu.ui.scanner.BarcodeScannerActivity.start(
            context = context,
            onFoundWarrantySerial = onFoundWarrantySerial
        )
    }

    /**
     * 2. Giỏ hàng Bán trực tiếp tại quầy POS đa sản phẩm (Mục 10.15 Báo cáo).
     */
    fun showMultiItemPosSheet(
        context: Context,
        onOrderCreated: (Order) -> Unit
    ) {
        val available = CartRepository.products.value.filter { it.inStock }
        if (available.isEmpty()) return

        val posCart = mutableListOf(CartItem(available.first(), 1))
        var etCustomer: TextInputEditText? = null
        var etPhone: TextInputEditText? = null
        var etDiscount: TextInputEditText? = null
        var paymentMode = "Tiền mặt tại quầy"

        StyledSheetHelper.showCustomSheet(
            context = context,
            badgeText = "🏪 QUẦY BÁN HÀNG POS",
            title = "Lập Hóa Đơn Bán Hàng Tại Quầy POS",
            subtitle = "Chọn linh kiện, tự trừ tồn kho & kích hoạt bảo hành điện tử",
            positiveText = "💵 Thanh toán & Xuất Hóa đơn POS",
            negativeText = "Đóng",
            onPositive = {
                if (posCart.isNotEmpty()) {
                    val disc = etDiscount?.text?.toString()?.toLongOrNull() ?: 0L
                    val order = CartRepository.createMultiItemPosOrder(
                        customerName = etCustomer?.text?.toString().orEmpty(),
                        customerPhone = etPhone?.text?.toString().orEmpty(),
                        paymentMethod = paymentMode,
                        posItems = posCart.toList(),
                        directDiscount = disc
                    )
                    onOrderCreated(order)
                }
            }
        ) { container, _ ->
            val d = context.resources.displayMetrics.density
            val itemsContainer = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
            }
            val tvTotalSummary = TextView(context).apply {
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#119C72"))
                setPadding(0, (6 * d).toInt(), 0, (10 * d).toInt())
            }

            fun refreshPosCartUi() {
                itemsContainer.removeAllViews()
                posCart.forEachIndexed { idx, item ->
                    val rowCard = MaterialCardView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = (6 * d).toInt() }
                        radius = 13 * d
                        cardElevation = 0f
                        strokeWidth = (1 * d).toInt()
                        strokeColor = ContextCompat.getColor(context, R.color.outline_soft)
                        setCardBackgroundColor(ContextCompat.getColor(context, R.color.surface_elevated))
                    }
                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        val p = (10 * d).toInt()
                        setPadding(p, p, p, p)
                    }
                    val tvInfo = TextView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        text = "${idx + 1}. ${item.product.name}\n${Formatters.vnd(context, item.product.price)} × ${item.quantity} = ${Formatters.vnd(context, item.lineTotal)}"
                        textSize = 12.5f
                        setTypeface(typeface, Typeface.BOLD)
                        setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                    }
                    val btnMinus = MaterialButton(context).apply {
                        layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (34 * d).toInt())
                        insetTop = 0; insetBottom = 0; minWidth = 0
                        setPadding(0, 0, 0, 0)
                        text = "−"
                        backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.surface_muted))
                        setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                        setOnClickListener {
                            if (item.quantity > 1) {
                                posCart[idx] = item.copy(quantity = item.quantity - 1)
                            } else {
                                posCart.removeAt(idx)
                            }
                            refreshPosCartUi()
                        }
                    }
                    val btnPlus = MaterialButton(context).apply {
                        layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (34 * d).toInt()).apply {
                            marginStart = (4 * d).toInt()
                        }
                        insetTop = 0; insetBottom = 0; minWidth = 0
                        setPadding(0, 0, 0, 0)
                        text = "+"
                        backgroundTintList = ColorStateList.valueOf(Color.parseColor("#6A57F2"))
                        setTextColor(Color.WHITE)
                        setOnClickListener {
                            if (item.quantity < item.product.stock) {
                                posCart[idx] = item.copy(quantity = item.quantity + 1)
                                refreshPosCartUi()
                            }
                        }
                    }
                    row.addView(tvInfo)
                    row.addView(btnMinus)
                    row.addView(btnPlus)
                    rowCard.addView(row)
                    itemsContainer.addView(rowCard)
                }
                val rawSub = posCart.sumOf { it.lineTotal }
                val disc = etDiscount?.text?.toString()?.toLongOrNull() ?: 0L
                val finalAmt = (rawSub - disc).coerceAtLeast(0L)
                tvTotalSummary.text =
                    "💰 Tổng đơn POS (${posCart.sumOf { it.quantity }} SP): ${Formatters.vnd(context, finalAmt)} · TT: $paymentMode"
            }

            // Nút thêm thêm sản phẩm vào giỏ POS
            val btnAddMore = MaterialButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (42 * d).toInt()
                ).apply { bottomMargin = (10 * d).toInt() }
                text = "+ Chọn thêm linh kiện vào hóa đơn POS"
                textSize = 12.5f
                cornerRadius = (12 * d).toInt()
                backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.brand_primary_container))
                setTextColor(ContextCompat.getColor(context, R.color.brand_on_primary_container))
                setOnClickListener {
                    val opts = available.map { p ->
                        StyledSheetHelper.OptionCardItem(
                            title = p.name,
                            subtitle = "${Formatters.vnd(context, p.price)} · Tồn: ${p.stock} SP",
                            badgeText = "[${p.categoryId}] SKU: ${p.id.uppercase()}"
                        )
                    }
                    StyledSheetHelper.showOptionCardsSheet(
                        context = context,
                        badgeText = "📦 CHỌN LINH KIỆN POS",
                        title = "Thêm sản phẩm vào đơn tại quầy",
                        subtitle = "Chạm để đưa vào hóa đơn POS",
                        options = opts
                    ) { which ->
                        val chosen = available[which]
                        val existIdx = posCart.indexOfFirst { it.product.id == chosen.id }
                        if (existIdx >= 0) {
                            val cur = posCart[existIdx]
                            posCart[existIdx] = cur.copy(quantity = (cur.quantity + 1).coerceAtMost(chosen.stock))
                        } else {
                            posCart.add(CartItem(chosen, 1))
                        }
                        refreshPosCartUi()
                    }
                }
            }

            container.addView(btnAddMore)
            container.addView(itemsContainer)
            container.addView(tvTotalSummary)

            etCustomer = StyledSheetHelper.addStyledInput(context, container, "Tên khách mua tại quầy", "Khách mua tại quầy")
            etPhone = StyledSheetHelper.addStyledInput(
                context,
                container,
                "SĐT khách kích hoạt bảo hành",
                "0909 888 999",
                InputType.TYPE_CLASS_PHONE
            )
            etDiscount = StyledSheetHelper.addStyledInput(
                context,
                container,
                "Chiết khấu trực tiếp tại quầy (VNĐ)",
                "0",
                InputType.TYPE_CLASS_NUMBER
            )
            etDiscount?.doAfterTextChanged { refreshPosCartUi() }

            val payRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            listOf("Tiền mặt tại quầy", "Quét VietQR POS").forEachIndexed { idx, label ->
                val btn = MaterialButton(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, (40 * d).toInt(), 1f).apply {
                        if (idx > 0) marginStart = (8 * d).toInt()
                    }
                    text = label
                    textSize = 11.5f
                    cornerRadius = (11 * d).toInt()
                    backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.surface_muted))
                    setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                    setOnClickListener {
                        paymentMode = label
                        refreshPosCartUi()
                    }
                }
                payRow.addView(btn)
            }
            container.addView(payRow)
            refreshPosCartUi()
        }
    }

    /**
     * 3. Lập Phiếu Nhập Kho chi tiết theo Nhà cung cấp & Giá vốn (Mục 10.20 Báo cáo).
     */
    fun showSupplierStockInSheet(
        context: Context,
        onMessage: (String) -> Unit
    ) {
        val catalog = CartRepository.products.value
        if (catalog.isEmpty()) return
        val lowStockList = catalog.filter { it.stock < 10 }
        var selectedProduct = lowStockList.firstOrNull() ?: catalog.first()
        val suppliers = listOf(
            "Nhà phân phối Synnex FPT",
            "Nhà phân phối Digiworld (DGW)",
            "Công ty Tin học Viễn Sơn",
            "Công ty TNHH Mai Hoàng"
        )
        var selectedSupplier = suppliers.first()
        var etQty: TextInputEditText? = null
        var etCostPrice: TextInputEditText? = null

        StyledSheetHelper.showCustomSheet(
            context = context,
            badgeText = "📦 PHIẾU NHẬP KHO NCC",
            title = "Lập Phiếu Nhập Kho Từ Nhà Cung Cấp",
            subtitle = "Cập nhật tồn kho trực tiếp & lưu chứng từ giá vốn nhập hàng",
            positiveText = "✅ Xác nhận Nhập kho & Lưu phiếu",
            negativeText = "Đóng",
            neutralText = "⚡ Nhập nhanh +20 cho toàn bộ ${lowStockList.size} mã sắp hết",
            onNeutral = { dialog ->
                val count = CartRepository.restockLowInventory()
                dialog.dismiss()
                onMessage("Đã nhập nhanh +20 tồn kho cho $count mã linh kiện sắp hết!")
            },
            onPositive = {
                val qty = etQty?.text?.toString()?.toIntOrNull()?.coerceAtLeast(1) ?: 15
                val cost = etCostPrice?.text?.toString()?.toLongOrNull()
                    ?: (selectedProduct.price * 82 / 100)
                val receipt = CartRepository.createSupplierStockInReceipt(
                    supplierName = selectedSupplier,
                    product = selectedProduct,
                    quantity = qty,
                    unitCostPrice = cost
                )
                onMessage("Đã lập phiếu ${receipt.id}: +${receipt.quantity} ${receipt.productName} (Tổng vốn: ${Formatters.vnd(context, receipt.totalCost)})")
            }
        ) { container, _ ->
            val d = context.resources.displayMetrics.density

            if (lowStockList.isNotEmpty()) {
                StyledSheetHelper.addHighlightCard(
                    context = context,
                    container = container,
                    badge = "⚠️ CẢNH BÁO HÀNG SẮP HẾT (${lowStockList.size} MÃ < 10 SP)",
                    title = lowStockList.take(3).joinToString(" · ") { "${it.name} (còn ${it.stock})" },
                    body = "Ưu tiên lập phiếu nhập bổ sung cho các mã tồn kho thấp ở trên."
                )
            }

            val btnPickSupplier = MaterialButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (44 * d).toInt()
                ).apply { bottomMargin = (8 * d).toInt() }
                text = "🏢 NCC: $selectedSupplier (Đổi)"
                textSize = 12f
                cornerRadius = (12 * d).toInt()
                backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.brand_primary_container))
                setTextColor(ContextCompat.getColor(context, R.color.brand_on_primary_container))
                setOnClickListener {
                    StyledSheetHelper.showOptionCardsSheet(
                        context = context,
                        badgeText = "🏢 CHỌN NHÀ CUNG CẤP",
                        title = "Danh sách Nhà phân phối chính hãng",
                        subtitle = "Chọn đơn vị xuất hóa đơn VAT đầu vào",
                        options = suppliers.map { StyledSheetHelper.OptionCardItem(it, "Đối tác phân phối ủy quyền chính hãng") }
                    ) { idx ->
                        selectedSupplier = suppliers[idx]
                        text = "🏢 NCC: $selectedSupplier (Đổi)"
                    }
                }
            }
            container.addView(btnPickSupplier)

            val tvTotalCostPreview = TextView(context).apply {
                textSize = 14f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(Color.parseColor("#119C72"))
                setPadding(0, (4 * d).toInt(), 0, (10 * d).toInt())
            }

            fun updateCostPreview() {
                val q = etQty?.text?.toString()?.toIntOrNull() ?: 15
                val c = etCostPrice?.text?.toString()?.toLongOrNull() ?: (selectedProduct.price * 82 / 100)
                tvTotalCostPreview.text = "💰 Tổng tiền vốn phiếu nhập: ${Formatters.vnd(context, q * c)}"
            }

            val btnPickProduct = MaterialButton(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (44 * d).toInt()
                ).apply { bottomMargin = (10 * d).toInt() }
                text = "📦 SP: ${selectedProduct.name} (Tồn: ${selectedProduct.stock})"
                textSize = 12f
                cornerRadius = (12 * d).toInt()
                backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.surface_elevated))
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                setOnClickListener {
                    StyledSheetHelper.showOptionCardsSheet(
                        context = context,
                        badgeText = "📦 CHỌN LINH KIỆN NHẬP KHO",
                        title = "Chọn mã linh kiện cần nhập hàng",
                        subtitle = "Hiển thị tồn kho thực tế hiện tại",
                        options = catalog.map {
                            StyledSheetHelper.OptionCardItem(
                                title = it.name,
                                subtitle = "Tồn hiện tại: ${it.stock} SP · Giá bán: ${Formatters.vnd(context, it.price)}",
                                badgeText = "[${it.categoryId}] SKU: ${it.id.uppercase()}"
                            )
                        }
                    ) { idx ->
                        selectedProduct = catalog[idx]
                        text = "📦 SP: ${selectedProduct.name} (Tồn: ${selectedProduct.stock})"
                        etCostPrice?.setText(((selectedProduct.price * 82 / 100) / 10_000L * 10_000L).toString())
                        updateCostPreview()
                    }
                }
            }
            container.addView(btnPickProduct)

            etQty = StyledSheetHelper.addStyledInput(
                context,
                container,
                "Số lượng nhập kho",
                "15",
                InputType.TYPE_CLASS_NUMBER
            )
            val suggestedCost = ((selectedProduct.price * 82 / 100) / 10_000L) * 10_000L
            etCostPrice = StyledSheetHelper.addStyledInput(
                context,
                container,
                "Đơn giá nhập vốn (VNĐ / SP)",
                suggestedCost.toString(),
                InputType.TYPE_CLASS_NUMBER
            )
            etQty?.doAfterTextChanged { updateCostPreview() }
            etCostPrice?.doAfterTextChanged { updateCostPreview() }
            container.addView(tvTotalCostPreview)
            updateCostPreview()

            val history = CartRepository.stockInReceipts.value.take(3)
            if (history.isNotEmpty()) {
                StyledSheetHelper.addHighlightCard(
                    context = context,
                    container = container,
                    badge = "🧾 LỊCH SỬ PHIẾU NHẬP KHO GẦN ĐÂY",
                    title = "Đã lưu ${CartRepository.stockInReceipts.value.size} chứng từ nhập kho",
                    body = history.joinToString("\n") {
                        "• ${it.id} (${it.supplierName}): +${it.quantity} ${it.productName} · Vốn: ${Formatters.vnd(context, it.totalCost)}"
                    }
                )
            }
        }
    }

    /**
     * 4. Quản lý Tài khoản Nhân viên & Khách hàng (Mục 7 Báo cáo - Chỉ Main có quyền).
     */
    fun showAccountManagementSheet(
        context: Context,
        onMessage: (String) -> Unit
    ) {
        val allAccs = CartRepository.getAllAccounts()
        val options = allAccs.map { acc ->
            val statusLabel = if (acc.isLocked) "🔒 ĐANG KHÓA" else "● HOẠT ĐỘNG"
            StyledSheetHelper.OptionCardItem(
                title = "${acc.fullName} (${acc.username})",
                subtitle = "SĐT: ${acc.phone} · Email: ${acc.email.ifBlank { "Chưa cập nhật" }}\n" +
                    if (acc.role == UserRole.MAIN) "Tài khoản Quản trị gốc (Không thể khóa)"
                    else "Chạm để ${if (acc.isLocked) "Mở khóa" else "Tạm khóa"} tài khoản này",
                badgeText = "${acc.role.displayName.uppercase()} · $statusLabel",
                accentColorHex = when {
                    acc.isLocked -> "#D93A55"
                    acc.role == UserRole.MAIN -> "#6A57F2"
                    acc.role == UserRole.STAFF -> "#119C72"
                    else -> "#2F8FE0"
                }
            )
        }

        StyledSheetHelper.showOptionCardsSheet(
            context = context,
            badgeText = "👥 QUẢN LÝ NHÂN VIÊN & NGƯỜI DÙNG",
            title = "Quản lý Tài khoản Hệ thống (${allAccs.size})",
            subtitle = "Chạm vào tài khoản để Khóa hoặc Mở khóa quyền truy cập",
            options = options,
            neutralText = "➕ Cấp phát Tài khoản Nhân viên mới",
            onNeutral = {
                promptCreateStaffAccount(context, onMessage)
            }
        ) { which ->
            val chosen = allAccs[which]
            if (chosen.role == UserRole.MAIN) {
                onMessage("Tài khoản Quản trị gốc 'main' luôn được bảo vệ!")
            } else {
                val updated = CartRepository.toggleAccountLock(chosen.username)
                if (updated != null) {
                    val stateStr = if (updated.isLocked) "ĐÃ TẠM KHÓA" else "ĐÃ MỞ KHÓA"
                    onMessage("$stateStr tài khoản '${updated.username}'!")
                }
            }
        }
    }

    private fun promptCreateStaffAccount(
        context: Context,
        onMessage: (String) -> Unit
    ) {
        var etFullName: TextInputEditText? = null
        var etUsername: TextInputEditText? = null
        var etPhone: TextInputEditText? = null
        var etPassword: TextInputEditText? = null

        StyledSheetHelper.showCustomSheet(
            context = context,
            badgeText = "➕ PROVISION NEW STAFF ACCOUNT",
            title = "Cấp Phát Tài Khoản Nhân Viên Mới",
            subtitle = "Nhân viên được phép xử lý đơn, bán POS, bảo hành & lập phiếu nhập kho",
            positiveText = "✅ Tạo tài khoản Nhân viên",
            negativeText = "Hủy",
            onPositive = {
                val err = CartRepository.createStaffAccount(
                    username = etUsername?.text?.toString().orEmpty(),
                    fullName = etFullName?.text?.toString().orEmpty(),
                    phone = etPhone?.text?.toString().orEmpty(),
                    password = etPassword?.text?.toString().orEmpty()
                )
                if (err != null) {
                    onMessage(err)
                } else {
                    onMessage("Đã cấp tài khoản Nhân viên mới thành công!")
                }
            }
        ) { container, _ ->
            etFullName = StyledSheetHelper.addStyledInput(context, container, "Họ tên Nhân viên", "Lê Quốc Huy (NV Bán hàng)")
            etUsername = StyledSheetHelper.addStyledInput(context, container, "Tên đăng nhập Nhân viên", "nhanvien2")
            etPhone = StyledSheetHelper.addStyledInput(context, container, "Số điện thoại", "0905 222 333", InputType.TYPE_CLASS_PHONE)
            etPassword = StyledSheetHelper.addStyledInput(
                context,
                container,
                "Mật khẩu cấp phát",
                "Nv1234",
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            )
        }
    }

    /**
     * 5. Bảng Tính Trả Góp 0% Lãi Suất với hiệu ứng Số Cuộn theo Lucian Prompt #423.
     */
    fun showInstallmentSimulatorSheet(
        context: Context,
        totalAmount: Long,
        itemTitle: String = "Bộ Cấu hình PC / Linh kiện"
    ) {
        val baseAmount = totalAmount.coerceAtLeast(3_500_000L)
        var months = 6
        var downPaymentPct = 20
        var lastMonthly = 0L

        StyledSheetHelper.showCustomSheet(
            context = context,
            badgeText = "💳 0% INTEREST INSTALLMENT PLAN · LUCIAN #423",
            title = "Bảng Tính Trả Góp 0% Lãi Suất",
            subtitle = "$itemTitle · Giá trị: ${Formatters.vnd(context, baseAmount)}",
            positiveText = "Đóng bảng tính",
            negativeText = null
        ) { container, _ ->
            val d = context.resources.displayMetrics.density

            // Thanh Segmented Toggle 3 kỳ hạn (3T / 6T / 12T) kiểu Lucian #423
            val segRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                background = GradientDrawable().apply {
                    cornerRadius = 99 * d
                    setColor(ContextCompat.getColor(context, R.color.seg_track_bg))
                }
                val p = (4 * d).toInt()
                setPadding(p, p, p, p)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (12 * d).toInt() }
            }

            // Card kết quả chính với số tiền cuộn lớn
            val priceCard = MaterialCardView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = (12 * d).toInt() }
                radius = 20 * d
                cardElevation = 2 * d
                strokeWidth = (1 * d).toInt()
                strokeColor = ContextCompat.getColor(context, R.color.outline_soft)
                setCardBackgroundColor(ContextCompat.getColor(context, R.color.surface_elevated))
            }

            val cardBox = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                val p = (18 * d).toInt()
                setPadding(p, p, p, p)
            }

            val topRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val tvPlanTitle = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                text = "Gói Trả góp 6 Tháng"
                textSize = 15f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            }
            val tvZeroBadge = TextView(context).apply {
                text = "✦ 0% LÃI SUẤT · DUYỆT 5P"
                textSize = 10.5f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(context, R.color.brand_on_primary_container))
                background = GradientDrawable().apply {
                    cornerRadius = 99 * d
                    setColor(ContextCompat.getColor(context, R.color.brand_primary_container))
                }
                setPadding((10 * d).toInt(), (4 * d).toInt(), (10 * d).toInt(), (4 * d).toInt())
            }
            topRow.addView(tvPlanTitle)
            topRow.addView(tvZeroBadge)

            val tvRollingMonthly = TextView(context).apply {
                textSize = 28f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(ContextCompat.getColor(context, R.color.brand_primary))
                setPadding(0, (8 * d).toInt(), 0, (4 * d).toInt())
            }

            val tvDetailBreakdown = TextView(context).apply {
                textSize = 12.8f
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                setLineSpacing(3 * d, 1.05f)
            }

            cardBox.addView(tvPlanTitle.parent as View)
            cardBox.addView(tvRollingMonthly)
            cardBox.addView(tvDetailBreakdown)
            priceCard.addView(cardBox)

            val periodButtons = mutableListOf<MaterialButton>()

            fun recalculate() {
                val downAmt = (baseAmount * downPaymentPct) / 100L
                val loanAmt = (baseAmount - downAmt).coerceAtLeast(0L)
                val monthly = loanAmt / months
                tvPlanTitle.text = "Kỳ hạn $months Tháng (Trả trước $downPaymentPct%)"
                LucianUiEffects.animateNumberRoll(
                    textView = tvRollingMonthly,
                    fromValue = if (lastMonthly == 0L) monthly else lastMonthly,
                    toValue = monthly
                ) { v -> "${Formatters.vnd(context, v)} / tháng" }
                lastMonthly = monthly

                tvDetailBreakdown.text = buildString {
                    appendLine("• Giá trị sản phẩm / dàn PC : ${Formatters.vnd(context, baseAmount)}")
                    appendLine("• Thanh toán trả trước ($downPaymentPct%) : ${Formatters.vnd(context, downAmt)}")
                    appendLine("• Số tiền góp hàng tháng    : ${Formatters.vnd(context, monthly)} × $months kỳ")
                    appendLine("✓ Miễn 100% phí chuyển đổi qua thẻ tín dụng & CCCD gắn chip")
                    append("✓ Vẫn áp dụng đầy đủ Voucher giảm giá & Bảo hành 36 tháng")
                }

                periodButtons.forEachIndexed { i, b ->
                    val m = listOf(3, 6, 12)[i]
                    val active = m == months
                    b.backgroundTintList = ColorStateList.valueOf(
                        if (active) ContextCompat.getColor(context, R.color.brand_primary) else Color.TRANSPARENT
                    )
                    b.setTextColor(
                        if (active) ContextCompat.getColor(context, R.color.brand_on_primary)
                        else ContextCompat.getColor(context, R.color.text_secondary)
                    )
                }
            }

            listOf(3 to "3 Tháng", 6 to "6 Tháng", 12 to "12 Tháng").forEach { (m, label) ->
                val btn = MaterialButton(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, (36 * d).toInt(), 1f)
                    insetTop = 0; insetBottom = 0
                    text = label
                    textSize = 12.5f
                    setTypeface(typeface, Typeface.BOLD)
                    cornerRadius = (99 * d).toInt()
                    elevation = 0f
                    setOnClickListener {
                        months = m
                        recalculate()
                    }
                }
                periodButtons += btn
                segRow.addView(btn)
            }

            // Hàng nút chọn tỷ lệ trả trước (20% / 30% / 50%)
            val downRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            listOf(20, 30, 50).forEachIndexed { idx, pct ->
                val btn = MaterialButton(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, (38 * d).toInt(), 1f).apply {
                        if (idx > 0) marginStart = (8 * d).toInt()
                    }
                    insetTop = 0; insetBottom = 0
                    text = "Trả trước $pct%"
                    textSize = 11.5f
                    cornerRadius = (11 * d).toInt()
                    backgroundTintList = ColorStateList.valueOf(Color.parseColor("#EEEBFF"))
                    setTextColor(Color.parseColor("#6A57F2"))
                    setOnClickListener {
                        downPaymentPct = pct
                        recalculate()
                    }
                }
                downRow.addView(btn)
            }

            container.addView(segRow)
            container.addView(priceCard)
            container.addView(downRow)
            recalculate()
        }
    }

    /**
     * 6. Flash Sale & Combo Nâng cấp PC Tiết kiệm (Mục 10.4 Banner Khuyến mãi).
     */
    fun showFlashComboSheet(
        context: Context,
        onRequireLogin: () -> Unit,
        onAddedCombo: (String) -> Unit
    ) {
        val catalog = CartRepository.products.value.associateBy { it.id }
        val combos = listOf(
            Triple(
                "⚡ Combo Nâng cấp Quốc dân Intel Gen 13 (Tiết kiệm 15%)",
                "Core i5-13400F + Mainboard B760M DDR4 + RAM Kingston Fury 16GB",
                listOf("cpu_00", "main_01", "ram_00")
            ),
            Triple(
                "🔥 Combo Chiến Game AAA Next-Gen DDR5",
                "AMD Ryzen 5 7600 + Mainboard B650M AM5 + RAM DDR5 + SSD NVMe 1TB",
                listOf("cpu_02", "main_04", "ram_03", "ssd_02")
            ),
            Triple(
                "💎 Combo Đồ họa & AI Render RTX 4070 SUPER",
                "Card ASUS RTX 4070 SUPER 12GB + Nguồn Corsair 750W 80+ Gold",
                listOf("vga_02", "psu_02")
            )
        )

        val options = combos.map { (title, sub, ids) ->
            val items = ids.mapNotNull { catalog[it] }
            val sum = items.sumOf { it.price }
            StyledSheetHelper.OptionCardItem(
                title = title,
                subtitle = "$sub\n💰 Trọn gói: ${Formatters.vnd(context, sum)} · Áp thêm mã PCPARTS500 giảm 500K!",
                badgeText = "FLASH SALE HÔM NAY · TƯƠNG THÍCH 100%",
                accentColorHex = "#D93A55"
            )
        }

        StyledSheetHelper.showOptionCardsSheet(
            context = context,
            badgeText = "⚡ FLASH SALE & UPGRADE COMBO DEALS",
            title = "Combo Linh Kiện Nâng Cấp Khuyến Mãi",
            subtitle = "Chạm vào gói Combo để thêm toàn bộ linh kiện tương thích vào Giỏ hàng",
            options = options
        ) { idx ->
            if (!CartRepository.isLoggedIn) {
                onRequireLogin()
                return@showOptionCardsSheet
            }
            val (title, _, ids) = combos[idx]
            val items = ids.mapNotNull { catalog[it] }.filter { it.inStock }
            CartRepository.addAll(items)
            CartRepository.applyPromoCode(CartRepository.PROMO_CODE_500K)
            onAddedCombo("Đã thêm $title (${items.size} món) & tự áp mã giảm 500.000 đ!")
        }
    }
}
