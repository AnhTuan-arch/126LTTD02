@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.util

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.text.TextUtils
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.CategoryIds
import com.example.applinhkiendientu.data.model.Order
import com.example.applinhkiendientu.data.model.OrderStatus
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.ui.widget.RevenueChartView
import java.util.Locale

/**
 * Helper chuyên trách tính toán dữ liệu Bảng Quản Trị Hệ Thống (Main Dashboard),
 * dựng dữ liệu 7 ngày / 30 ngày, cơ cấu doanh thu theo danh mục (Donut),
 * render Top 3 bán chạy gọn gàng và mở BottomSheet chi tiết đơn hàng của từng ngày được chọn.
 */
object AdminDashboardHelper {

    data class DashboardSnapshot(
        val totalRevenueText: String,
        val todayOrdersText: String,
        val stockSummaryText: String,
        val pendingCount: Int,
        val sevenDayPoints: List<RevenueChartView.DayPoint>,
        val thirtyDayPoints: List<RevenueChartView.DayPoint>,
        val categorySlices: List<RevenueChartView.CategorySlice>,
        val topProducts: List<Pair<String, Int>>
    )

    fun buildSnapshot(
        context: Context,
        products: List<Product>,
        orders: List<Order>
    ): DashboardSnapshot {
        val validOrders = orders.filter { it.status != OrderStatus.CANCELLED && it.status != OrderStatus.RETURNED }
        val pendingCount = orders.count {
            it.status == OrderStatus.PENDING || it.status == OrderStatus.RETURN_REQUESTED
        }
        val lowOrOut = products.count { it.stock < 10 }
        val outCount = products.count { it.stock <= 0 }

        // Tính doanh thu thực từ các đơn trong Repository + nền lịch sử 6 ngày trước
        val repoRevenue = validOrders.sumOf { it.totalAmount }
        val historicalSixDaysVnd = (8_600_000L + 11_480_000L + 9_600_000L + 15_000_000L + 10_500_000L + 18_300_000L)
        val grandTotalRevenue = repoRevenue + historicalSixDaysVnd

        // Đơn hôm nay: các đơn mới tạo hoặc đơn mẫu mới nhất (#PC20102601 trở đi)
        val todayOrders = validOrders.filter { !it.createdAt.startsWith("15/10") }
        val todayAmount = todayOrders.sumOf { it.totalAmount }.coerceAtLeast(5_210_000L)
        val todayMil = (todayAmount / 1_000_000f).coerceAtLeast(5.2f)
        val todayTopProd = todayOrders
            .flatMap { it.items }
            .groupBy { shortenHardwareName(it.product.name) }
            .maxByOrNull { e -> e.value.sumOf { it.quantity } }
            ?.key ?: "Intel Core i5-13400F"

        val todaySummaries = if (todayOrders.isNotEmpty()) {
            todayOrders.map { o ->
                "${o.id} · ${o.customerName} · ${Formatters.vnd(context, o.totalAmount)} (${o.status.label})"
            }
        } else {
            listOf("#PC20102601 · Nguyễn Minh Anh · 5.210.000 đ (Chờ xử lý)")
        }

        // Ngày 15/10 khớp với đơn thật #PC15102608 trong kho dữ liệu
        val oct15Real = validOrders.filter { it.createdAt.startsWith("15/10") }
        val oct15Summaries = oct15Real.map { o ->
            "${o.id} · ${o.customerName} · ${Formatters.vnd(context, o.totalAmount)} (${o.status.label})"
        } + "#PC15102612 · Trần Quốc Bảo · 11.480.000 đ (Hoàn thành)"

        val sevenDays = listOf(
            RevenueChartView.DayPoint(
                key = "14/10",
                label = "14/10",
                fullDateLabel = "Ngày 14/10/2026",
                millionVnd = 8.6f,
                orderCount = 2,
                topProduct = "RTX 4060 WINDFORCE 8GB",
                orderSummaries = listOf(
                    "#PC14102601 · Lê Hoàng Nam · 6.290.000 đ (Hoàn thành)",
                    "#PC14102605 · Phạm Thu Hà · 2.310.000 đ (Hoàn thành)"
                )
            ),
            RevenueChartView.DayPoint(
                key = "15/10",
                label = "15/10",
                fullDateLabel = "Ngày 15/10/2026",
                millionVnd = 12.6f,
                orderCount = oct15Summaries.size,
                topProduct = "Kingston NV2 500GB NVMe",
                orderSummaries = oct15Summaries
            ),
            RevenueChartView.DayPoint(
                key = "16/10",
                label = "16/10",
                fullDateLabel = "Ngày 16/10/2026",
                millionVnd = 9.6f,
                orderCount = 2,
                topProduct = "Intel Core i5-13400F",
                orderSummaries = listOf(
                    "#PC16102602 · Võ Minh Tuấn · 5.490.000 đ (Hoàn thành)",
                    "#PC16102609 · Đặng Gia Huy · 4.110.000 đ (Hoàn thành)"
                )
            ),
            RevenueChartView.DayPoint(
                key = "17/10",
                label = "17/10",
                fullDateLabel = "Ngày 17/10/2026",
                millionVnd = 15.0f,
                orderCount = 3,
                topProduct = "ASUS ROG RTX 4060 Ti 8GB",
                orderSummaries = listOf(
                    "#PC17102603 · Hoàng Gia Bảo · 12.890.000 đ (Hoàn thành)",
                    "#POS1710261 · Khách mua tại quầy · 2.110.000 đ (Hoàn thành)"
                )
            ),
            RevenueChartView.DayPoint(
                key = "18/10",
                label = "18/10",
                fullDateLabel = "Ngày 18/10/2026",
                millionVnd = 10.5f,
                orderCount = 2,
                topProduct = "MSI PRO B760M-A WIFI",
                orderSummaries = listOf(
                    "#PC18102604 · Ngô Thanh Tùng · 7.200.000 đ (Hoàn thành)",
                    "#PC18102607 · Bùi Khánh Linh · 3.300.000 đ (Hoàn thành)"
                )
            ),
            RevenueChartView.DayPoint(
                key = "19/10",
                label = "19/10",
                fullDateLabel = "Ngày 19/10/2026",
                millionVnd = 18.3f,
                orderCount = 4,
                topProduct = "ASUS DUAL RTX 4070 SUPER",
                orderSummaries = listOf(
                    "#PC19102602 · Phan Nhật Minh · 16.990.000 đ (Đang giao)",
                    "#POS1910268 · Khách lẻ tại quầy · 1.310.000 đ (Hoàn thành)"
                )
            ),
            RevenueChartView.DayPoint(
                key = "TODAY",
                label = "H.nay",
                fullDateLabel = "Hôm nay (${todayOrders.size.coerceAtLeast(1)} đơn)",
                millionVnd = todayMil,
                orderCount = todayOrders.size.coerceAtLeast(1),
                topProduct = todayTopProd,
                orderSummaries = todaySummaries
            )
        )

        val thirtyDays = listOf(
            RevenueChartView.DayPoint(
                "22/09", "22/09", "Ngày 22/09/2026", 14.2f, 3, "Core i5-12400F",
                listOf("#PC22092601 · Trương Văn Kiên · 14.200.000 đ (Hoàn thành)")
            ),
            RevenueChartView.DayPoint(
                "26/09", "26/09", "Ngày 26/09/2026", 19.5f, 4, "RTX 4060 Ti ROG Strix",
                listOf("#PC26092604 · Lý Minh Khôi · 19.500.000 đ (Hoàn thành)")
            ),
            RevenueChartView.DayPoint(
                "30/09", "30/09", "Ngày 30/09/2026", 11.8f, 2, "G.Skill Trident Z5 32GB",
                listOf("#PC30092602 · Vũ Hải Đăng · 11.800.000 đ (Hoàn thành)")
            ),
            RevenueChartView.DayPoint(
                "04/10", "04/10", "Ngày 04/10/2026", 22.4f, 5, "Ryzen 7 7800X3D",
                listOf("#PC04102609 · Nguyễn Quốc Hưng · 22.400.000 đ (Hoàn thành)")
            ),
            RevenueChartView.DayPoint(
                "08/10", "08/10", "Ngày 08/10/2026", 16.1f, 3, "Samsung 990 PRO 1TB",
                listOf("#PC08102603 · Mai Phương Thảo · 16.100.000 đ (Hoàn thành)")
            ),
            RevenueChartView.DayPoint(
                "12/10", "12/10", "Ngày 12/10/2026", 24.8f, 5, "RTX 4070 SUPER 12GB",
                listOf("#PC12102606 · Đỗ Anh Quân · 24.800.000 đ (Hoàn thành)")
            ),
            sevenDays[3],
            sevenDays.last()
        )

        // Tính cơ cấu doanh thu theo Danh mục cho biểu đồ Tròn / Donut
        val catMap = linkedMapOf(
            CategoryIds.VGA to 31_200_000L,
            CategoryIds.CPU to 22_400_000L,
            CategoryIds.MAIN to 11_800_000L,
            CategoryIds.RAM to 8_900_000L,
            CategoryIds.SSD to 7_600_000L
        )
        validOrders.flatMap { it.items }.forEach { ci ->
            val key = if (catMap.containsKey(ci.product.categoryId)) ci.product.categoryId else CategoryIds.SSD
            catMap[key] = (catMap[key] ?: 0L) + ci.lineTotal
        }
        val catTotal = catMap.values.sum().coerceAtLeast(1L)
        val palette = listOf(
            Color.parseColor("#06B6D4"),
            Color.parseColor("#10B981"),
            Color.parseColor("#8B5CF6"),
            Color.parseColor("#F59E0B"),
            Color.parseColor("#EC4899")
        )
        val slices = catMap.entries.mapIndexed { idx, (cat, amt) ->
            RevenueChartView.CategorySlice(
                categoryId = cat,
                label = cat,
                amountVnd = amt,
                percent = amt * 100f / catTotal,
                colorInt = palette[idx % palette.size]
            )
        }

        // Top 3 sản phẩm bán chạy gọn gàng
        val soldCounts = linkedMapOf<String, Int>()
        validOrders.flatMap { it.items }.forEach { item ->
            val shortName = shortenHardwareName(item.product.name)
            soldCounts[shortName] = (soldCounts[shortName] ?: 0) + item.quantity
        }
        if (soldCounts.size < 3) {
            soldCounts.putIfAbsent("ASUS ROG RTX 4060 Ti 8GB", 3)
            soldCounts.putIfAbsent("Intel Core i5-13400F", 2)
            soldCounts.putIfAbsent("Kingston NV2 500GB NVMe", 2)
        }
        val top3 = soldCounts.entries
            .sortedByDescending { it.value }
            .take(3)
            .map { it.key to it.value }

        val milTotal = grandTotalRevenue / 1_000_000f
        return DashboardSnapshot(
            totalRevenueText = String.format(Locale.US, "%.1f tr", milTotal),
            todayOrdersText = "${todayOrders.size.coerceAtLeast(1)} đơn",
            stockSummaryText = "${products.size} mã · $lowOrOut sắp hết" + if (outCount > 0) " ($outCount hết)" else "",
            pendingCount = pendingCount,
            sevenDayPoints = sevenDays,
            thirtyDayPoints = thirtyDays,
            categorySlices = slices,
            topProducts = top3
        )
    }

    fun shortenHardwareName(raw: String): String {
        val cleaned = raw
            .replace("Card đồ họa ", "", ignoreCase = true)
            .replace("Bo mạch chủ ", "", ignoreCase = true)
            .replace("Vi xử lý ", "", ignoreCase = true)
            .trim()
        return if (cleaned.length > 30) cleaned.take(29).trimEnd() + "…" else cleaned
    }

    /**
     * Đổ danh sách Top 3 bán chạy dạng 3 hàng ngang gọn gàng (Hạng + Tên 1 dòng + Số lượng).
     */
    fun renderTopSellingRows(
        context: Context,
        container: LinearLayout,
        topProducts: List<Pair<String, Int>>
    ) {
        container.removeAllViews()
        val d = context.resources.displayMetrics.density
        val textPrimary = ContextCompat.getColor(context, R.color.text_primary)
        val brandColor = ContextCompat.getColor(context, R.color.brand_primary)
        val badgeBgColor = ContextCompat.getColor(context, R.color.brand_primary_container)

        topProducts.forEachIndexed { idx, (name, qty) ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (idx > 0) topMargin = (5 * d).toInt()
                }
            }

            val tvRank = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams((22 * d).toInt(), (22 * d).toInt())
                gravity = Gravity.CENTER
                text = "${idx + 1}"
                textSize = 11f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(brandColor)
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(badgeBgColor)
                }
            }

            val tvName = TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = (8 * d).toInt()
                    marginEnd = (8 * d).toInt()
                }
                text = name
                textSize = 12.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(textPrimary)
            }

            val tvQty = TextView(context).apply {
                text = "Đã bán $qty"
                textSize = 11.5f
                setTypeface(typeface, Typeface.BOLD)
                setTextColor(brandColor)
            }

            row.addView(tvRank)
            row.addView(tvName)
            row.addView(tvQty)
            container.addView(row)
        }
    }

    /**
     * Mở BottomSheet hiển thị đầy đủ thông tin ngày được chọn trên biểu đồ & danh sách đơn ngày đó.
     */
    fun showDayDetailBottomSheet(
        context: Context,
        point: RevenueChartView.DayPoint,
        allOrders: List<Order>,
        onOpenAllOrdersTab: () -> Unit
    ) {
        val amountVnd = (point.millionVnd * 1_000_000L).toLong()
        StyledSheetHelper.showCustomSheet(
            context = context,
            badgeText = "📊 CHI TIẾT DOANH THU THEO NGÀY",
            title = point.fullDateLabel,
            subtitle = "Doanh thu: ${Formatters.vnd(context, amountVnd)} · ${point.orderCount} đơn bán ra",
            positiveText = "Mở danh sách Đơn hàng",
            negativeText = "Đóng",
            onPositive = { onOpenAllOrdersTab() }
        ) { container, sheet ->
            StyledSheetHelper.addHighlightCard(
                context = context,
                container = container,
                badge = "🏆 BÁN CHẠY NHẤT TRONG NGÀY",
                title = point.topProduct,
                body = "Tổng doanh thu ghi nhận: ${Formatters.vnd(context, amountVnd)} (${point.orderCount} đơn hoàn tất / đang xử lý)."
            )

            point.orderSummaries.forEachIndexed { idx, summary ->
                val orderCode = summary.substringBefore(" ").trim()
                val matchedRealOrder = allOrders.firstOrNull { it.id.equals(orderCode, ignoreCase = true) }
                val card = StyledSheetHelper.addHighlightCard(
                    context = context,
                    container = container,
                    badge = "ĐƠN HÀNG #${idx + 1}" + if (matchedRealOrder != null) " · CHẠM XEM HÓA ĐƠN" else "",
                    title = summary.substringBeforeLast("(").trim(),
                    body = "Trạng thái: " + summary.substringAfterLast("(", "Hoàn thành)").removeSuffix(")")
                )
                if (matchedRealOrder != null) {
                    card.isClickable = true
                    card.isFocusable = true
                    card.setOnClickListener {
                        sheet.dismiss()
                        CheckoutFlowHelper.showOrderFullInvoiceDialog(context, matchedRealOrder)
                    }
                }
            }
        }
    }

    /**
     * Mở bảng lọc nhanh Tồn kho (Hết hàng & Sắp hết < 10 SP) kèm nút nhập bổ sung nhanh.
     */
    fun showLowStockInventorySheet(
        context: Context,
        products: List<Product>,
        onOpenSupplierReceipt: () -> Unit,
        onQuickRestockAll: () -> Unit,
        onSelectProduct: (Product) -> Unit
    ) {
        val sortedLow = products
            .filter { it.stock < 10 }
            .sortedBy { it.stock }

        val outCount = sortedLow.count { it.stock <= 0 }
        val lowCount = sortedLow.count { it.stock in 1..9 }

        if (sortedLow.isEmpty()) {
            StyledSheetHelper.showCustomSheet(
                context = context,
                badgeText = "📦 KIỂM TRA TỒN KHO",
                title = "Tồn kho ổn định (${products.size} mã)",
                subtitle = "Tất cả linh kiện đều còn từ 10 sản phẩm trở lên",
                positiveText = "Lập phiếu Nhập kho",
                negativeText = "Đóng",
                onPositive = { onOpenSupplierReceipt() }
            ) { container, _ ->
                StyledSheetHelper.addHighlightCard(
                    context = context,
                    container = container,
                    badge = "✓ KHO ĐỦ HÀNG",
                    title = "0 mã hết hàng · 0 mã sắp hết",
                    body = "Bạn vẫn có thể lập phiếu nhập kho mới từ nhà cung cấp bất cứ lúc nào."
                )
            }
            return
        }

        val options = sortedLow.map { p ->
            val statusBadge = if (p.stock <= 0) "HẾT HÀNG (0 SP)" else "SẮP HẾT (CÒN ${p.stock} SP)"
            StyledSheetHelper.OptionCardItem(
                title = p.name,
                subtitle = "Danh mục: ${p.categoryId} · Giá bán: ${Formatters.vnd(context, p.price)}",
                badgeText = "[$statusBadge] · SKU: ${p.id.uppercase()}",
                accentColorHex = if (p.stock <= 0) "#E11D48" else "#D97706"
            )
        }

        StyledSheetHelper.showOptionCardsSheet(
            context = context,
            badgeText = "📦 CẢNH BÁO TỒN KHO",
            title = "Hết hàng ($outCount) · Sắp hết ($lowCount)",
            subtitle = "Chạm vào sản phẩm để xem chi tiết hoặc bấm Nhập bổ sung +20 bên dưới",
            options = options,
            neutralText = "⚡ Nhập nhanh +20 cho tất cả (${sortedLow.size} mã)",
            onNeutral = { onQuickRestockAll() }
        ) { which ->
            sortedLow.getOrNull(which)?.let(onSelectProduct)
        }
    }
}
