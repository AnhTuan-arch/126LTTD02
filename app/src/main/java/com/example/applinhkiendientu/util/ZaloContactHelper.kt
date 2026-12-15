@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.Toast

/**
 * Tiện ích dùng chung kết nối trực tiếp Zalo Shop PC Parts (0796777437):
 * - Mở thẳng `https://zalo.me/0796777437` bằng Zalo hoặc trình duyệt.
 * - Bọc an toàn trong `try-catch`: nếu máy ảo không có ứng dụng xử lý URL thì tự động
 *   copy số `0796777437` vào Clipboard và hiện thông báo, tuyệt đối không bao giờ crash.
 */
object ZaloContactHelper {

    const val SHOP_ZALO_PHONE = "0796777437"
    const val SHOP_ZALO_URL = "https://zalo.me/0796777437"

    fun openShopZalo(context: Context, anchorForToast: View? = null) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(SHOP_ZALO_URL)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            copyZaloToClipboard(context, anchorForToast)
        }
    }

    fun copyZaloToClipboard(context: Context, anchorForToast: View? = null) {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            clipboard?.setPrimaryClip(ClipData.newPlainText("Zalo Shop PC Parts", SHOP_ZALO_PHONE))
        } catch (_: Exception) {
            // Bỏ qua nếu dịch vụ clipboard không khả dụng
        }
        val msg = "Đã sao chép Zalo Shop: $SHOP_ZALO_PHONE"
        if (anchorForToast != null) {
            LucianUiEffects.showStackedToast(context, msg, anchorForToast)
        } else {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Mở BottomSheet gọn gàng gồm 2 lựa chọn khi khách bấm nút "Tư vấn":
     * 1. Nhắn Zalo Shop (0796777437)
     * 2. Chat AI Tư vấn cấu hình
     */
    fun showConsultChoiceSheet(
        context: Context,
        anchorForToast: View? = null,
        onOpenAiChat: () -> Unit
    ) {
        val options = listOf(
            StyledSheetHelper.OptionCardItem(
                title = "💬 Nhắn Zalo Shop ($SHOP_ZALO_PHONE)",
                subtitle = "Liên hệ trực tiếp chủ shop hỗ trợ báo giá, kiểm tra kho & bảo hành nhanh",
                badgeText = "ZALO TRỰC TUYẾN · PHẢN HỒI NGAY",
                accentColorHex = "#0284C7"
            ),
            StyledSheetHelper.OptionCardItem(
                title = "🤖 Chat AI Tư vấn Cấu hình & Linh kiện",
                subtitle = "Phân tích tương thích tự động, gợi ý cấu hình theo nhu cầu & ngân sách 24/7",
                badgeText = "TRỢ LÝ AI THÔNG MINH",
                accentColorHex = "#0D9488"
            )
        )

        StyledSheetHelper.showOptionCardsSheet(
            context = context,
            badgeText = "💬 HỖ TRỢ & TƯ VẤN KHÁCH HÀNG",
            title = "Bạn muốn liên hệ theo cách nào?",
            subtitle = "Hỗ trợ trực tiếp qua Zalo Shop ($SHOP_ZALO_PHONE) hoặc Trợ lý AI",
            options = options
        ) { which ->
            when (which) {
                0 -> openShopZalo(context, anchorForToast)
                1 -> onOpenAiChat()
            }
        }
    }
}
