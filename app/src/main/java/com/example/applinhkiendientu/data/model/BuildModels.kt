@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.data.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import java.security.MessageDigest

/**
 * Mã danh mục linh kiện dùng trong chức năng Tự Build PC và Trang chủ.
 */
object CategoryIds {
    const val CPU = "CPU"
    const val MAIN = "MAIN"
    const val RAM = "RAM"
    const val VGA = "VGA"
    const val SSD = "SSD"
    const val PSU = "PSU"
    const val CASE = "CASE"
    const val COOLER = "COOLER"
}

/**
 * Tiện ích băm mật khẩu một chiều SHA-256 (Mục 9 Bảo mật trong Báo cáo Đợt 2).
 * Không lưu mật khẩu dạng văn bản thuần xuống cơ sở dữ liệu SQLite.
 */
object SecurityHash {
    fun sha256(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = digest.digest(("PCPARTS_SALT_2026::$raw").toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

/**
 * Mô hình dữ liệu Sản phẩm linh kiện (`Product`).
 */
data class Product(
    val id: String,
    val name: String,
    val categoryId: String,
    val price: Long,
    val image: String,
    val stock: Int,
    val socket: String? = null,
    val ramType: String? = null,
    val tdp: Int = 0,
    val wattage: Int = 0,
    val brand: String = "",
    val description: String = "",
    val warrantyMonths: Int = 36,
    val formFactor: String? = null,
    val discountPercent: Int = 15,
    val imageUrls: List<String> = emptyList()
) {
    val inStock: Boolean get() = stock > 0
    val psuWattage: Int get() = if (wattage > 0) wattage else tdp

    /** Danh sách đầy đủ các URL ảnh sản phẩm (2 - 4 ảnh thật, luôn fallback an toàn về `image`). */
    val galleryImages: List<String>
        get() = imageUrls.filter { it.isNotBlank() }.ifEmpty {
            if (image.isNotBlank()) listOf(image) else emptyList()
        }

    /** Giá gốc niêm yết trước khuyến mãi (hiển thị gạch ngang theo Lucian Prompt #441). */
    val originalPrice: Long
        get() {
            val pct = discountPercent.coerceIn(0, 75)
            return if (pct == 0) price else ((price * 100L) / (100 - pct) / 10_000L) * 10_000L
        }

    val supportedSockets: List<String>
        get() = socket?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

    val supportedFormFactors: List<String>
        get() = formFactor?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()

    fun supportsSocket(target: String?): Boolean =
        target != null && supportedSockets.any { it.equals(target, ignoreCase = true) }

    fun supportsRamType(target: String?): Boolean =
        target != null && ramType.equals(target, ignoreCase = true)

    fun supportsFormFactor(target: String?): Boolean =
        target == null || supportedFormFactors.isEmpty() ||
            supportedFormFactors.any { it.equals(target, ignoreCase = true) }
}

/**
 * Một dòng danh mục linh kiện trong màn hình Tự Build PC (`BuildCategory`).
 */
data class BuildCategory(
    val id: String,
    val name: String,
    @param:DrawableRes val icon: Int,
    val isRequired: Boolean,
    val selectedProduct: Product? = null,
    @param:StringRes val nameRes: Int = 0
) {
    val isSelected: Boolean get() = selectedProduct != null
}

/**
 * Gợi ý giải thích lý do danh sách linh kiện đang được lọc tương thích.
 */
sealed interface FilterHint {
    data class Socket(val socket: String, val sourceProduct: Product) : FilterHint
    data class RamType(val ramType: String, val sourceProduct: Product) : FilterHint
    data class MinWattage(val minWattage: Int) : FilterHint
    data class MaxTdp(val maxTdp: Int, val psu: Product) : FilterHint
    data class FormFactor(val formFactor: String, val sourceProduct: Product) : FilterHint
}

/** Nguồn gốc của danh sách "Linh kiện đề xuất" (Rule 3). */
sealed interface SuggestionSource {
    data object Default : SuggestionSource
    data class FromMainboard(val mainboard: Product) : SuggestionSource
    data class FromCpu(val cpu: Product) : SuggestionSource
    data class NextMissing(val category: BuildCategory) : SuggestionSource
    data object Completed : SuggestionSource
}

/** Cấu hình mẫu gợi ý 1 chạm (Preset PC Build). */
data class PresetBuild(
    val id: String,
    val title: String,
    val subtitle: String,
    val productIds: List<String>
)

/** Cấu hình PC do người dùng lưu lại. */
data class SavedBuild(
    val id: String,
    val name: String,
    val createdAt: String,
    val productIds: List<String>,
    val totalPrice: Long,
    val totalTdp: Int
)

/** Đánh giá & nhận xét sản phẩm (5 sao). */
data class ProductReview(
    val productId: String,
    val authorName: String,
    val rating: Int,
    val comment: String,
    val createdAt: String
)

/** Một dòng sản phẩm trong giỏ hàng (hỗ trợ Checkbox chọn mua từng món lẻ). */
data class CartItem(
    val product: Product,
    val quantity: Int = 1,
    val isSelected: Boolean = true
) {
    val lineTotal: Long get() = product.price * quantity
}

/**
 * Vai trò người dùng (đầy đủ 4 tác nhân theo Mục 6 & 7 Báo cáo Word):
 * - [GUEST]   : Khách vãng lai (chỉ xem sản phẩm & xem đánh giá, tra cứu bảo hành khi nhập đúng SĐT/Mã đơn).
 * - [CUSTOMER]: Khách hàng (tự đăng ký tài khoản rồi đăng nhập).
 * - [STAFF]   : Nhân viên bán hàng / kỹ thuật (xử lý đơn online, bán tại quầy POS, tiếp nhận bảo hành, nhập kho).
 * - [MAIN]    : Quản trị viên Main (tài khoản mặc định: `main` / `Abc123` - toàn quyền sản phẩm, kho, nhân sự, doanh thu).
 */
enum class UserRole(val displayName: String) {
    GUEST("Khách vãng lai"),
    CUSTOMER("Khách hàng"),
    STAFF("Nhân viên"),
    MAIN("Main (Quản trị)")
}

/** Thông tin tài khoản người dùng (hỗ trợ mã hóa mật khẩu SHA-256, Email hồ sơ & Khóa tài khoản). */
data class UserAccount(
    val username: String,
    val passwordHash: String,
    val fullName: String,
    val phone: String,
    val role: UserRole,
    val email: String = "",
    val isLocked: Boolean = false
) {
    fun matchesPassword(rawPassword: String): Boolean =
        passwordHash == SecurityHash.sha256(rawPassword) || passwordHash == rawPassword
}

/** Trạng thái đơn hàng (bổ sung trạng thái Yêu cầu trả hàng & Đã trả hàng). */
enum class OrderStatus(val label: String, val stepIndex: Int) {
    PENDING("Chờ xử lý", 1),
    SHIPPING("Đang giao", 2),
    COMPLETED("Hoàn thành", 3),
    RETURN_REQUESTED("Yêu cầu trả hàng", 2),
    RETURNED("Đã hoàn trả", 3),
    CANCELLED("Đã hủy", 0)
}

/**
 * Hình thức đóng gói / lắp ráp khi đặt hàng:
 * - [UNBOXED_SELF_BUILD]: Giao hàng còn nguyên Box để khách tự lắp (Phí lắp: 0 đ, tặng kèm link Video hướng dẫn lắp ráp).
 * - [SHOP_ASSEMBLED]    : Shop lắp ráp hoàn chỉnh, đi dây gọn, cài sẵn Win/Driver & test nhiệt độ (Phí lắp: 250.000 đ).
 */
enum class AssemblyOption(
    val label: String,
    val fee: Long,
    val videoGuideUrl: String
) {
    UNBOXED_SELF_BUILD(
        label = "Hàng còn nguyên Box (Tự lắp tại nhà)",
        fee = 0L,
        videoGuideUrl = "https://www.youtube.com/results?search_query=huong+dan+tu+lap+rap+pc+chi+tiet+tai+nha"
    ),
    SHOP_ASSEMBLED(
        label = "Shop lắp ráp hoàn chỉnh & đi dây chuẩn",
        fee = 250_000L,
        videoGuideUrl = ""
    )
}

/** Đơn hàng của khách hàng hoặc đơn bán tại quầy (POS). */
data class Order(
    val id: String,
    val createdAt: String,
    val customerName: String,
    val customerPhone: String,
    val address: String,
    val paymentMethod: String,
    val items: List<CartItem>,
    val discountAmount: Long = 0L,
    val shippingFee: Long = 30_000L,
    val status: OrderStatus = OrderStatus.PENDING,
    val returnReason: String = "",
    val assemblyOption: AssemblyOption = AssemblyOption.UNBOXED_SELF_BUILD,
    val customerUsername: String = "",
    val isPaidOnline: Boolean = false,
    val scheduledDate: String = ""
) {
    val subtotal: Long get() = items.sumOf { it.lineTotal }
    val assemblyFee: Long get() = assemblyOption.fee
    val totalAmount: Long get() = (subtotal + assemblyFee - discountAmount + shippingFee).coerceAtLeast(0L)
    val summaryTitle: String
        get() = items.joinToString(" + ") { "${it.product.name} × ${it.quantity}" }
}

/** Phiếu Nhập Kho chi tiết theo Nhà cung cấp & Giá vốn (Mục 10.20 Báo cáo). */
data class StockInReceipt(
    val id: String,
    val createdAt: String,
    val supplierName: String,
    val productId: String,
    val productName: String,
    val quantity: Int,
    val unitCostPrice: Long,
    val createdBy: String
) {
    val totalCost: Long get() = quantity * unitCostPrice
}

/** Thông báo gửi tới tài khoản Main / Nhân viên. */
data class AdminNotification(
    val id: String,
    val title: String,
    val message: String,
    val createdAt: String,
    val orderId: String? = null,
    val isRead: Boolean = false
)

/** Thông tin phiếu bảo hành điện tử & phiếu tiếp nhận bảo hành tại cửa hàng. */
data class WarrantyRecord(
    val serialNumber: String,
    val productName: String,
    val orderId: String,
    val customerPhone: String,
    val purchaseDate: String,
    val expiryDate: String,
    val isActive: Boolean = true,
    val issueDescription: String = "",
    val deviceCondition: String = ""
)
