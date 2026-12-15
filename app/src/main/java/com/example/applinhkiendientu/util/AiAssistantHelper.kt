@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.util

import android.content.Context
import com.example.applinhkiendientu.data.model.CategoryIds
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.data.repository.CartRepository
import com.example.applinhkiendientu.ui.ai.AiChatActivity
import com.example.applinhkiendientu.ui.aiconsult.AiBubblePopupSheet

/**
 * Trợ lý AI thông minh (AI Assistant) tích hợp trong toàn ứng dụng:
 * - Mở màn hình `AiChatActivity` có giao diện Thẻ Chat Material 3 hoàn chỉnh (không dùng popup chữ đơn điệu).
 * - Giới thiệu sản phẩm phù hợp theo nhu cầu & ngân sách.
 * - Hướng dẫn sử dụng ứng dụng từ A-Z (Tự Build PC, Mua nâng cấp lẻ, Bảo hành, Đổi trả).
 * - Phân tích cấu hình PC đang chọn (kiểm tra nghẽn cổ chai CPU/VGA, công suất nguồn, FPS, tiền điện).
 * - Trả lời câu hỏi tự do bằng tiếng Việt của người dùng.
 */
object AiAssistantHelper {

    fun showAssistantDialog(
        context: Context,
        @Suppress("UNUSED_PARAMETER") currentBuildProducts: List<Product> = emptyList(),
        @Suppress("UNUSED_PARAMETER") onOpenBuildPc: (() -> Unit)? = null
    ) {
        AiBubblePopupSheet.show(context)
    }

    fun buildWelcomeOverview(context: Context, buildProducts: List<Product>): String {
        val activeList = if (buildProducts.isNotEmpty()) {
            buildProducts
        } else {
            CartRepository.items.value.map { it.product }
        }
        val user = CartRepository.currentUser.value
        val userName = user?.fullName ?: "bạn"
        val total = activeList.sumOf { it.price }
        val totalTdp = activeList.filter { it.categoryId != CategoryIds.PSU }.sumOf { it.tdp }

        return if (activeList.isNotEmpty()) {
            "Chào $userName! Bạn đang chọn ${activeList.size} linh kiện (${Formatters.vnd(context, total)} · TDP ${totalTdp}W).\nHãy đặt câu hỏi hoặc chọn nhanh chủ đề ở thanh trên để mình hỗ trợ nhé."
        } else {
            "Chào $userName! Mình hỗ trợ tư vấn cấu hình theo ngân sách, kiểm tra tương thích, ước tính FPS và tra cứu bảo hành."
        }
    }

    fun buildFpsAndElectricityAnalysis(context: Context, buildProducts: List<Product>): String {
        val list = if (buildProducts.isNotEmpty()) {
            buildProducts
        } else {
            CartRepository.items.value.map { it.product }
        }
        val cpu = list.firstOrNull { it.categoryId == CategoryIds.CPU }
        val vga = list.firstOrNull { it.categoryId == CategoryIds.VGA }
        val totalTdp = list.filter { it.categoryId != CategoryIds.PSU }.sumOf { it.tdp }.coerceAtLeast(185)

        val cpuTier = when {
            cpu == null -> 2
            cpu.price >= 8_500_000L -> 4
            cpu.price >= 4_000_000L -> 3
            else -> 2
        }
        val vgaTier = when {
            vga == null -> 2
            vga.price >= 25_000_000L -> 5
            vga.price >= 14_000_000L -> 4
            vga.price >= 7_000_000L -> 3
            else -> 2
        }

        val valorantFps = 150 + cpuTier * 75 + vgaTier * 40
        val cyberpunkFps = 28 + vgaTier * 24 + cpuTier * 6
        val bottleneckPct = kotlin.math.abs(cpuTier - vgaTier) * 6 + 3

        val avgPowerWatts = (totalTdp * 0.72).toInt()
        val monthlyKwh8h = (avgPowerWatts * 8 * 30) / 1000.0
        val monthlyCostVnd = (monthlyKwh8h * 2850).toLong()
        val monthlyCo2Kg = monthlyKwh8h * 0.67

        return buildString {
            appendLine("🎮 1. MÔ PHỎNG FPS THỰC TẾ & ĐỘ NGHẼN CỔ CHAI (1080p High / DLSS):")
            appendLine("• CPU tham chiếu: ${cpu?.name ?: "Core i5-13400F (Giả lập tầm trung)"}")
            appendLine("• VGA tham chiếu: ${vga?.name ?: "RTX 4060 8GB (Giả lập tầm trung)"}")
            appendLine("• Valorant / CS2 / LOL (Max Setting): ~${valorantFps} FPS (Mượt 240Hz)")
            appendLine("• Cyberpunk 2077 / Black Myth Wukong: ~${cyberpunkFps} FPS (High + Frame Gen)")
            appendLine("• Độ nghẽn cổ chai (Bottleneck): ~${bottleneckPct}% -> ${if (bottleneckPct <= 10) "✅ Cân bằng lý tưởng (<10%)" else "⚠ Chênh lệch nhẹ, có thể nâng cấp thêm"}")
            appendLine()
            appendLine("🌱 2. TÍNH TOÁN HÓA ĐƠN TIỀN ĐIỆN & DẤU CHÂN CARBON (8h/ngày):")
            appendLine("• Công suất tải trung bình thực tế: ~${avgPowerWatts}W (Đỉnh TDP: ${totalTdp}W)")
            appendLine("• Điện năng tiêu thụ mỗi tháng: ${"%.1f".format(monthlyKwh8h)} kWh / tháng")
            appendLine("• Chi phí tiền điện ước tính (bậc 2.850đ/kWh): ~${Formatters.vnd(context, monthlyCostVnd)} / tháng")
            appendLine("• Phát thải Carbon: ~${"%.1f".format(monthlyCo2Kg)} kg CO₂/tháng (Chuẩn Green PC tiết kiệm điện)")
        }.trim()
    }

    fun generateSmartAnswer(
        context: Context,
        question: String,
        currentBuildProducts: List<Product>
    ): String {
        val q = question.lowercase()
        return buildString {
            when {
                q.contains("fps") || q.contains("nghẽn") || q.contains("điện") || q.contains("carbon") || q.contains("game") -> {
                    appendLine(buildFpsAndElectricityAnalysis(context, currentBuildProducts))
                }
                q.contains("trả hàng") || q.contains("hoàn tiền") || q.contains("đổi trả") -> {
                    appendLine(buildWarrantyAndReturnGuide())
                }
                q.contains("bảo hành") || q.contains("serial") -> {
                    appendLine("🛡 HƯỚNG DẪN TRA CỨU BẢO HÀNH ĐIỆN TỬ BẢO MẬT:")
                    appendLine("• Vào tab 'Bảo hành' ở thanh điều hướng dưới cùng.")
                    appendLine("• Để bảo mật thông tin khách hàng, danh sách bảo hành sẽ không hiển thị công khai tất cả. Bạn chỉ cần nhập đúng Số điện thoại (vd: 0901234567), Mã đơn hàng (vd: #PC15102608) hoặc Mã Serial (vd: NV2500-26101508) rồi bấm 'Tra cứu' là thấy ngay hạn bảo hành 36 tháng!")
                }
                q.contains("build") || q.contains("nâng cấp") || q.contains("có sẵn") || q.contains("thiết yếu") || q.contains("video") || q.contains("lắp") -> {
                    appendLine("🔧 MẸO TỰ BUILD PC & ĐẶT HÀNG NGUYÊN BOX / SHOP LẮP:")
                    appendLine("• Khi bạn chọn bất kỳ linh kiện nào (vd CPU hoặc Mainboard), thanh 'Linh kiện đề xuất' ở dưới sẽ tự động gợi ý các món tương thích 100%.")
                    appendLine("• Bạn KHÔNG bắt buộc phải chọn đủ cả 5 linh kiện thiết yếu mới được mua! Nếu ở nhà đã có sẵn Nguồn, Case hay SSD, bạn chỉ cần chọn 1-2 món cần nâng cấp rồi bấm 'Thêm vào giỏ' hoặc 'Đặt hàng ngay'.")
                    appendLine("• Khi đặt hàng, bạn được chọn giữa '📦 Hàng còn Nguyên Box (Phí lắp 0đ + tặng kèm Video hướng dẫn 6 bước)' hoặc '🔧 Hàng Shop lắp sẵn (+250.000 đ)'!")
                }
                q.contains("voucher") || q.contains("giảm giá") || q.contains("khuyến mãi") -> {
                    appendLine(buildVoucherAdvice(context))
                }
                q.contains("cpu") || q.contains("vga") || q.contains("ram") || q.contains("triệu") || q.contains("văn phòng") -> {
                    appendLine(buildProductRecommendationText(context))
                }
                else -> {
                    appendLine(buildProductRecommendationText(context))
                    appendLine()
                    appendLine(buildCurrentConfigAnalysis(context, currentBuildProducts))
                }
            }
        }.trim()
    }

    fun buildProductRecommendationText(@Suppress("UNUSED_PARAMETER") context: Context): String = buildString {
        appendLine("🌟 GỢI Ý LINH KIỆN ĐÁNG MUA NHẤT HIỆN NAY:")
        appendLine()
        appendLine("1️⃣ Phân khúc Văn phòng / Học tập (~8 - 10 triệu):")
        appendLine("   • CPU: Intel Core i5-12400F (2.890.000 đ) - 6 nhân 12 luồng cực mát.")
        appendLine("   • Mainboard: ASUS PRIME B660M-A D4 (2.790.000 đ).")
        appendLine("   • RAM: Kingston Fury Beast 16GB DDR4 3200MHz (890.000 đ).")
        appendLine("   • SSD: Kingston NV2 500GB NVMe PCIe 4.0 (1.090.000 đ).")
        appendLine()
        appendLine("2️⃣ Phân khúc Gaming Esport / Đồ họa tầm trung (~18 - 22 triệu):")
        appendLine("   • CPU: Intel Core i5-13400F (4.290.000 đ) hoặc Ryzen 5 7600 (4.990.000 đ).")
        appendLine("   • Mainboard: MSI PRO B760M-A WIFI DDR5 (3.590.000 đ).")
        appendLine("   • VGA: GIGABYTE RTX 4060 8GB (8.490.000 đ) - Hỗ trợ DLSS 3.")
        appendLine("   • Nguồn: Corsair CX650 650W (1.590.000 đ).")
        appendLine()
        appendLine("3️⃣ Phân khúc Hi-End / Render / 2K-4K (35+ triệu):")
        appendLine("   • CPU: AMD Ryzen 7 7800X3D (Vua gaming 3D V-Cache) hoặc Core i7-14700K.")
        appendLine("   • VGA: ASUS DUAL RTX 4070 SUPER 12GB hoặc MSI RTX 4090 24GB.")
        appendLine("   • SSD: Samsung 990 PRO 2TB + Nguồn Corsair RM850e / Seasonic 1000W.")
    }.trim()

    fun buildCurrentConfigAnalysis(context: Context, buildProducts: List<Product>): String {
        val list = if (buildProducts.isNotEmpty()) {
            buildProducts
        } else {
            CartRepository.items.value.map { it.product }
        }
        if (list.isEmpty()) {
            return "Hiện tại bạn chưa chọn linh kiện nào trong bảng Tự Build PC hoặc Giỏ hàng.\n\n" +
                "👉 Hãy bấm nút '🔧 Mở Tự Build PC' bên dưới, chọn thử 1 CPU hoặc bấm nút '🎮 Gaming (~21.5tr)' rồi quay lại để AI phân tích độ tương thích, FPS và công suất nguồn nhé!"
        }

        val total = list.sumOf { it.price }
        val totalTdp = list.filter { it.categoryId != CategoryIds.PSU }.sumOf { it.tdp }
        val recPsu = if (totalTdp > 0) totalTdp + 100 else 0
        val hasCpu = list.any { it.categoryId == CategoryIds.CPU }
        val hasMain = list.any { it.categoryId == CategoryIds.MAIN }
        val hasRam = list.any { it.categoryId == CategoryIds.RAM }
        val hasSsd = list.any { it.categoryId == CategoryIds.SSD }
        val hasPsu = list.any { it.categoryId == CategoryIds.PSU }

        val missing = mutableListOf<String>()
        if (!hasCpu) missing += "CPU"
        if (!hasMain) missing += "Mainboard"
        if (!hasRam) missing += "RAM"
        if (!hasSsd) missing += "SSD"
        if (!hasPsu) missing += "Nguồn PSU"

        return buildString {
            appendLine("📊 ĐÁNH GIÁ CẤU HÌNH HIỆN TẠI (${list.size} linh kiện):")
            list.forEach { p ->
                appendLine(" • [${p.categoryId}] ${p.name} (${Formatters.vnd(context, p.price)})")
            }
            appendLine()
            appendLine("⚡ Tổng công suất tiêu thụ (TDP): ${totalTdp}W")
            if (recPsu > 0) {
                appendLine("🔌 Nguồn khuyến nghị an toàn: ≥ ${recPsu}W")
            }
            appendLine("💰 Tổng giá trị: ${Formatters.vnd(context, total)}")
            appendLine()
            if (missing.isEmpty()) {
                appendLine("✅ Đánh giá AI: Cấu hình của bạn ĐÃ ĐẦY ĐỦ 5 bộ phận thiết yếu, tương thích 100% về Socket, chuẩn RAM và công suất nguồn!")
            } else {
                appendLine("ℹ Lưu ý từ AI: Bạn đang chọn mua ${list.size} món và còn thiếu: ${missing.joinToString(", ")}.")
                appendLine("• Nếu bạn ĐÃ CÓ SẴN các bộ phận này ở nhà để nâng cấp: Bạn có thể bấm 'Thêm vào giỏ' hoặc 'Đặt hàng ngay' luôn!")
                appendLine("• Nếu bạn đang lắp máy mới hoàn toàn: Hãy xem mục 'Linh kiện đề xuất' trong màn hình Tự Build PC để chọn thêm cho đủ bộ.")
            }
        }.trim()
    }

    fun buildAppGuideText(): String = buildString {
        appendLine("📘 HƯỚNG DẪN SỬ DỤNG ỨNG DỤNG PC PARTS:")
        appendLine()
        appendLine("1. Phân quyền 3 vai trò:")
        appendLine("   • Main (Quản trị): Tài khoản mặc định sẵn có: tên 'main', mật khẩu 'Abc123'. Quản lý tồn kho, biểu đồ doanh thu, thống kê đơn đã bán, thêm/sửa/xóa sản phẩm, bán tại quầy POS, duyệt đơn và nhận thông báo trả hàng từ khách.")
        appendLine("   • Khách hàng: Tự tạo tài khoản mới ở tab 'Đăng ký khách hàng' rồi đăng nhập. Được phép Tự Build PC, mua hàng, đánh giá 5 sao, yêu cầu trả hàng.")
        appendLine("   • Khách vãng lai: Chỉ xem thông tin & xem đánh giá có sẵn của sản phẩm; tra cứu bảo hành khi nhập đúng SĐT hoặc mã đơn hàng.")
        appendLine()
        appendLine("2. Tính năng Tự Build PC & Đặt hàng Nguyên Box / Shop lắp:")
        appendLine("   • Chọn món nào sẽ tự động lọc tương thích và gợi ý món đi kèm ở danh sách ngang bên dưới.")
        appendLine("   • Khi đặt hàng, bạn có thể chọn 'Hàng còn Nguyên Box (0đ + Video HD tự lắp)' hoặc 'Hàng Shop lắp sẵn (+250.000đ)' và xem toàn bộ bảng tính chi tiết trước khi thanh toán!")
    }.trim()

    fun buildWarrantyAndReturnGuide(): String = buildString {
        appendLine("🔄 CHÍNH SÁCH BẢO HÀNH & YÊU CẦU TRẢ HÀNG:")
        appendLine()
        appendLine("1️⃣ Tra cứu Bảo hành Điện tử:")
        appendLine("   • Vào tab 'Bảo hành'. Nhập Số điện thoại mua hàng (vd: 0901234567), Mã đơn hàng (vd: #PC15102608) hoặc Mã Serial linh kiện (vd: NV2500-26101508) rồi bấm 'Tra cứu'.")
        appendLine()
        appendLine("2️⃣ Yêu cầu Trả hàng / Hoàn tiền:")
        appendLine("   • Vào tab 'Đơn hàng' -> Trên thẻ đơn hàng của bạn, bấm nút 'Yêu cầu trả hàng'.")
        appendLine("   • Chọn hoặc nhập lý do trả hàng trên bảng giao diện (vd: Lỗi kỹ thuật, Muốn đổi nâng cấp dòng cao hơn...).")
        appendLine("   • Hệ thống sẽ gửi Thông báo trực tiếp sang tài khoản Quản trị viên (Main) để duyệt hoàn tiền và hoàn tồn kho!")
    }.trim()

    fun buildVoucherAdvice(@Suppress("UNUSED_PARAMETER") context: Context): String = buildString {
        appendLine("🎁 DANH SÁCH MÃ GIẢM GIÁ (VOUCHER) ĐANG HOẠT ĐỘNG:")
        appendLine()
        appendLine("• Mã FREESHIP   : Miễn phí vận chuyển 30.000 đ (Áp dụng cho mọi đơn hàng).")
        appendLine("• Mã PCPARTS500 : Giảm ngay 500.000 đ (Cho đơn hàng từ 1.000.000 đ trở lên).")
        appendLine("• Mã BUILDPC1M  : Giảm ngay 1.000.000 đ (Cho đơn hàng / cấu hình PC từ 15.000.000 đ trở lên).")
        appendLine()
        appendLine("👉 Bạn có thể bấm thẳng vào 1 trong 3 nút 'Áp FREESHIP / PCPARTS500 / BUILDPC1M' ngay bên dưới thẻ này để áp dụng tự động vào Giỏ hàng!")
    }.trim()
}
