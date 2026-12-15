@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.applinhkiendientu.data.model.AssemblyOption
import com.example.applinhkiendientu.data.model.Order
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.ui.order.OrderPortalActivity

/**
 * Bộ điều phối quy trình Đặt hàng 2 bước & Thống kê chi tiết Đơn hàng đã bán:
 * - Chuyển toàn bộ sang màn hình giao diện đầy đủ [OrderPortalActivity] và bảng trượt Material 3 [StyledSheetHelper].
 * - Không còn bất kỳ hộp thoại AlertDialog chữ đơn điệu nào.
 */
object CheckoutFlowHelper {

    private var pendingOrderSuccessCallback: ((Order) -> Unit)? = null

    fun notifyOrderPlaced(order: Order) {
        pendingOrderSuccessCallback?.invoke(order)
        pendingOrderSuccessCallback = null
    }

    /**
     * Mở trang Đặt hàng & Xác nhận Toàn bộ Thông tin Đơn hàng (OrderPortalActivity - MODE_CHECKOUT).
     */
    fun startCheckoutFlow(
        context: Context,
        initialAddress: String = "25 Nguyễn Văn Cừ, P. Chợ Quán, TP. Hồ Chí Minh",
        initialPaymentMethod: String = "COD",
        onOrderSuccess: (Order) -> Unit
    ) {
        val items = CartRepository.items.value
        if (items.isEmpty()) return
        pendingOrderSuccessCallback = onOrderSuccess
        val intent = OrderPortalActivity.createCheckoutIntent(
            context = context,
            initialAddress = initialAddress,
            initialPaymentMethod = initialPaymentMethod
        )
        context.startActivity(intent)
    }

    /**
     * Mở trang Giao diện Video Hướng dẫn Tự lắp ráp PC 6 bước chi tiết (dành cho đơn hàng Nguyên Box).
     */
    fun openVideoTutorial(context: Context) {
        val url = AssemblyOption.UNBOXED_SELF_BUILD.videoGuideUrl
        StyledSheetHelper.showCustomSheet(
            context = context,
            badgeText = "🎬 DIY PC ASSEMBLY MASTERCLASS · 4K VIDEO GUIDE",
            title = "Video Hướng dẫn Tự lắp PC tại nhà",
            subtitle = "Dành cho đơn hàng Nguyên Box · Hướng dẫn từng bước chuẩn kỹ thuật",
            positiveText = "▶ Mở Video trên YouTube",
            negativeText = "Đóng",
            onPositive = {
                try {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    context.startActivity(intent)
                } catch (_: Exception) {
                }
            }
        ) { container, _ ->
            StyledSheetHelper.addHighlightCard(
                context = context,
                container = container,
                badge = "🔗 ĐƯỜNG LINK VIDEO HƯỚNG DẪN TRỰC TUYẾN",
                title = url,
                body = "Bấm nút '▶ Mở Video trên YouTube' bên dưới để xem video trực quan hoặc làm theo 6 bước chuẩn kỹ thuật ngay dưới đây:",
                bgColorHex = "#0F172A",
                strokeColorHex = "#1E3A8A",
                badgeColorHex = "#38BDF8",
                darkThemeCard = true
            )

            val steps = listOf(
                Triple(
                    "BƯỚC 1 · 00:00 - 03:15",
                    "Lắp CPU vào Socket Mainboard",
                    "Mở hộp Mainboard đặt lên bề mặt chống tĩnh điện, gạt lẫy Socket và đặt nhẹ CPU khớp theo đúng dấu tam giác vàng ở góc."
                ),
                Triple(
                    "BƯỚC 2 · 03:16 - 06:00",
                    "Tra keo tản nhiệt & Bắt Tản nhiệt CPU",
                    "Tra lượng keo tản nhiệt bằng hạt đậu giữa lưng CPU, bóc seal đồng đế tản nhiệt và bắt vít đối xứng theo hình chữ X."
                ),
                Triple(
                    "BƯỚC 3 · 06:01 - 08:30",
                    "Lắp bộ nhớ RAM Dual-Channel",
                    "Mở chốt khóa khe RAM (ưu tiên khe A2 & B2 để chạy Dual-Channel), ấn thẳng đứng đều 2 đầu đến khi nghe tiếng 'tách'."
                ),
                Triple(
                    "BƯỚC 4 · 08:31 - 11:20",
                    "Lắp ổ cứng SSD M.2 NVMe PCIe",
                    "Cắm thanh SSD M.2 nghiêng góc 30 độ vào khe M.2_1 sát CPU nhất, ấn nhẹ xuống và khóa chốt / vặn ốc cố định."
                ),
                Triple(
                    "BƯỚC 5 · 11:21 - 15:45",
                    "Đặt Mainboard vào Vỏ Case & Đi dây Nguồn PSU",
                    "Bắt ốc Standoff cố định Mainboard vào Case, lắp Nguồn PSU và cắm cáp 24-pin ATX + 8-pin CPU EPS + dây Front Panel."
                ),
                Triple(
                    "BƯỚC 6 · 15:46 - 20:00",
                    "Lắp Card đồ họa VGA rời & Khởi động BIOS",
                    "Cắm VGA vào khe PCIe x16 trên cùng, bắt ốc cố định vào khung Case và cắm đủ nguồn 8-pin PCIe / 16-pin 12VHPWR."
                )
            )

            steps.forEach { (stepBadge, stepTitle, stepDesc) ->
                StyledSheetHelper.addHighlightCard(
                    context = context,
                    container = container,
                    badge = stepBadge,
                    title = stepTitle,
                    body = stepDesc,
                    bgColorHex = "#F8FAFC",
                    strokeColorHex = "#BFDBFE"
                )
            }
        }
    }

    /**
     * Mở trang Hóa đơn Chi tiết đầy đủ của 1 đơn hàng (OrderPortalActivity - MODE_ORDER_INVOICE).
     */
    fun showOrderFullInvoiceDialog(
        context: Context,
        order: Order,
        @Suppress("UNUSED_PARAMETER") titlePrefix: String = "📄 Chi tiết Đơn hàng"
    ) {
        val intent = OrderPortalActivity.createOrderInvoiceIntent(
            context = context,
            orderId = order.id
        )
        context.startActivity(intent)
    }

    /**
     * Mở trang Thống kê toàn bộ Đơn hàng đã bán & Biểu đồ Doanh thu dành cho tài khoản Main (OrderPortalActivity - MODE_ADMIN_STATS).
     */
    fun showAdminSoldOrdersStatsDialog(context: Context) {
        val intent = OrderPortalActivity.createAdminStatsIntent(context)
        context.startActivity(intent)
    }
}
