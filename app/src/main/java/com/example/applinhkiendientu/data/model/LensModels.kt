@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.data.model

/**
 * Các mô hình dữ liệu cho tính năng "📸 AI Hardware Lens" (Chụp ảnh nhận diện linh kiện).
 * Gồm đủ 3 nhóm thông tin:
 * 1. Thông tin bắt buộc trên nhãn hàng hóa (Nghị định 43/2017/NĐ-CP, sửa đổi bởi NĐ 111/2021/NĐ-CP).
 * 2. Thông tin bán hàng & thuyết phục khách (giá, ưu đãi, hình ảnh/video, lợi ích, hậu mãi, chứng nhận).
 * 3. Thông tin quản lý dữ liệu & truy xuất (SKU, mã vạch, QR, sê-ri, phân loại, tồn kho).
 */

/** Nguồn gốc của một trường thông tin, hiển thị cho người dùng biết độ tin cậy. */
enum class LensSource(val label: String) {
    AI_IMAGE("AI đọc từ ảnh chụp"),
    STORE_DB("Dữ liệu kho cửa hàng"),
    REFERENCE("Thông tin tham chiếu hãng")
}

/** Nhóm 1: Thông tin bắt buộc trên nhãn / bao bì. */
data class LensLabelInfo(
    val legalName: String,
    val manufacturer: String,
    val responsibleOrg: String,
    val origin: String,
    val quantity: String,
    val weight: String,
    val mfgDate: String,
    val expiry: String,
    val composition: String,
    val usageStorage: String,
    val warnings: String,
    val source: LensSource
)

/** Nhóm 3: Thông tin quản lý dữ liệu & truy xuất nguồn gốc. */
data class LensTraceInfo(
    val sku: String,
    val partNumber: String,
    val barcodeEan13: String,
    val barcodeFromImage: Boolean,
    val serialNumber: String,
    val serialFromImage: Boolean,
    val traceUrl: String,
    val categoryName: String,
    val variant: String,
    val stockText: String,
    val shelfLocation: String
)

/** Kết quả AI trả về (đã parse từ JSON) trước khi gộp với dữ liệu kho. */
data class AiLensPayload(
    val isPcComponent: Boolean = true,
    val matchedCatalogId: String? = null,
    val productName: String = "",
    val brand: String = "",
    val category: String = "",
    val modelCode: String = "",
    val confidence: Int = 0,
    val legalName: String = "",
    val manufacturer: String = "",
    val responsibleOrg: String = "",
    val origin: String = "",
    val quantity: String = "",
    val weight: String = "",
    val mfgDate: String = "",
    val expiry: String = "",
    val composition: String = "",
    val usageStorage: String = "",
    val warnings: String = "",
    val serial: String = "",
    val barcode: String = "",
    val partNumber: String = "",
    val socket: String = "",
    val ramType: String = "",
    val tdpW: Int = 0,
    val psuW: Int = 0,
    val formFactor: String = "",
    val variant: String = "",
    val highlights: List<String> = emptyList(),
    val functionUsage: String = "",
    val suitableFor: List<String> = emptyList(),
    val certifications: List<String> = emptyList(),
    val estimatedPriceVnd: Long = 0L,
    val notes: String = ""
)

/** Kết quả nhận diện đầy đủ hiển thị trên màn hình "Chi tiết Sản phẩm & Truy xuất". */
data class HardwareLensResult(
    val storeProduct: Product?,
    val displayName: String,
    val brand: String,
    val categoryId: String,
    val confidencePct: Int,
    val recognizedBy: LensSource,
    val isSoldInStore: Boolean,
    // Nhóm 2 - Bán hàng
    val salePrice: Long,
    val listPrice: Long,
    val discountPct: Int,
    val shippingText: String,
    val promoTags: List<String>,
    val highlights: List<String>,
    val postSales: List<String>,
    val certifications: List<String>,
    val rating: Double,
    val reviewCount: Int,
    val soldCount: Int,
    // Công dụng & tương thích
    val functionUsage: String,
    val suitableFor: List<String>,
    val compatibleStoreParts: List<String>,
    val buildCompatibility: List<String>,
    val hasBuildConflict: Boolean,
    // Nhóm 1 & 3
    val label: LensLabelInfo,
    val trace: LensTraceInfo,
    val aiNotes: String
)
