@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.ui.buildpc

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.example.applinhkiendientu.R
import com.example.applinhkiendientu.data.model.BuildCategory
import com.example.applinhkiendientu.data.model.CategoryIds.CASE
import com.example.applinhkiendientu.data.model.CategoryIds.COOLER
import com.example.applinhkiendientu.data.model.CategoryIds.CPU
import com.example.applinhkiendientu.data.model.CategoryIds.MAIN
import com.example.applinhkiendientu.data.model.CategoryIds.PSU
import com.example.applinhkiendientu.data.model.CategoryIds.RAM
import com.example.applinhkiendientu.data.model.CategoryIds.SSD
import com.example.applinhkiendientu.data.model.CategoryIds.VGA
import com.example.applinhkiendientu.data.model.FilterHint
import com.example.applinhkiendientu.data.model.Product
import com.example.applinhkiendientu.data.model.SuggestionSource
import com.example.applinhkiendientu.data.repository.CartRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Trạng thái hiển thị của màn hình Tự Build PC (single source of truth cho UI).
 */
data class BuildPcUiState(
    val categories: List<BuildCategory> = emptyList(),
    val totalPrice: Long = 0L,
    /** Số danh mục đã chọn linh kiện (Rule 1: buildProgress). */
    val buildProgress: Int = 0,
    val selectedCount: Int = 0,
    val totalCount: Int = 0,
    val requiredSelectedCount: Int = 0,
    val requiredCount: Int = 0,
    /** Tổng TDP của hệ thống (W) - chủ yếu CPU + VGA. */
    val totalTdp: Int = 0,
    /** Công suất nguồn tối thiểu đề xuất = totalTdp + 100W (0 nếu chưa có linh kiện tiêu thụ điện). */
    val recommendedPsuWattage: Int = 0,
    val suggestions: List<Product> = emptyList(),
    val suggestionSource: SuggestionSource = SuggestionSource.Default,
    /** Cho phép Thêm vào giỏ & Đặt hàng ngay khi đã chọn từ 1 linh kiện trở lên. */
    val canAddToCart: Boolean = false,
    /** Đã chọn đủ cả 5 linh kiện thiết yếu (CPU, MAIN, RAM, SSD, PSU) hay chưa. */
    val isFullEssentialBuild: Boolean = false
)

/**
 * Sự kiện một lần (one-shot) gửi sang Activity: mở bottom sheet, hiện Snackbar, xác nhận thiếu linh kiện...
 */
sealed interface BuildPcEvent {
    data class OpenPicker(
        val category: BuildCategory,
        val products: List<Product>,
        val hints: List<FilterHint>
    ) : BuildPcEvent

    data class ProductSelected(
        val product: Product,
        /** Các linh kiện bị tự động gỡ vì không còn tương thích với [product]. */
        val removedByConflict: List<Product>
    ) : BuildPcEvent

    data class ProductRemoved(val product: Product) : BuildPcEvent
    data class OutOfStock(val product: Product) : BuildPcEvent
    data class MissingRequired(val categories: List<BuildCategory>) : BuildPcEvent
    /**
     * Hiện hộp thoại lưu ý khi khách bấm Thêm vào giỏ hoặc Đặt hàng mà chưa chọn đủ 5 bộ phận thiết yếu
     * (vì khách có thể đã có sẵn linh kiện đó ở nhà).
     */
    data class ConfirmMissingEssentials(
        val missingCategories: List<BuildCategory>,
        val isDirectOrder: Boolean
    ) : BuildPcEvent
    data class AddedToCart(val itemCount: Int, val totalPrice: Long) : BuildPcEvent
    data class OpenDirectCheckout(val products: List<Product>, val totalPrice: Long) : BuildPcEvent
    data class PresetApplied(val presetName: String, val itemCount: Int) : BuildPcEvent
}

/**
 * ViewModel của chức năng Tự Build PC.
 *
 * Quy tắc nghiệp vụ:
 *  - Rule 1 (Auto-calculate): Mỗi lần thêm/bỏ linh kiện -> tính lại ngay `totalPrice` và `buildProgress`.
 *  - Rule 2 (Compatibility Filtering):
 *      + Đã chọn CPU (vd socket LGA1700) -> khi chọn Mainboard CHỈ trả về Mainboard có `socket == "LGA1700"`.
 *      + Đã chọn Mainboard (vd hỗ trợ DDR5) -> khi chọn RAM CHỈ trả về RAM có `ramType == "DDR5"`.
 *      + Đã chọn CPU và VGA -> tính tổng TDP, khi chọn Nguồn (PSU) CHỈ trả về PSU có `wattage >= (Tổng TDP + 100W)`.
 *      + Đã chọn Mainboard (vd chuẩn kích thước ATX) -> Vỏ Case phải hỗ trợ chuẩn ATX.
 *  - Rule 3 (Smart Auto-Suggestions):
 *      + Khi chọn Mainboard -> tự động gợi ý RAM (đúng chuẩn DDR) và SSD vào danh sách ngang.
 *      + Khi chọn CPU -> tự động gợi ý Mainboard (đúng socket) và Tản nhiệt (Cooler) tương thích.
 */
class BuildPcViewModel(
    private val savedStateHandle: SavedStateHandle = SavedStateHandle()
) : ViewModel() {

    companion object {
        const val PSU_HEADROOM_WATT = 100
        const val MIN_ESSENTIAL_COMPONENTS = 5

        const val PRESET_OFFICE = "OFFICE"
        const val PRESET_GAMING = "GAMING"
        const val PRESET_WORKSTATION = "WORKSTATION"

        private const val MAX_SUGGESTIONS = 10
        private const val MAX_SUGGESTIONS_PER_CATEGORY = 5
        private const val KEY_SELECTED_IDS = "selected_product_ids"
        private const val KEY_TRIGGER_ID = "suggestion_trigger_id"

        private val POWER_HUNGRY_CATEGORIES = setOf(CPU, VGA)
        private val CONFLICT_CHECK_ORDER = listOf(PSU, COOLER, CASE, RAM, MAIN, CPU, VGA, SSD)

        /**
         * Danh sách sản phẩm mẫu (Catalog chuẩn) dùng cho cả Tự Build PC, Trang chủ & SQLite.
         * Mỗi linh kiện thuộc đủ 8 nhóm đều gắn từ 2 - 4 URL ảnh thật trực tiếp (.jpg/.png).
         */
        fun getMockProducts(): List<Product> {
            fun productWithGallery(
                id: String,
                name: String,
                categoryId: String,
                price: Long,
                urls: List<String>,
                stock: Int,
                socket: String? = null,
                ramType: String? = null,
                tdp: Int = 0,
                wattage: Int = 0,
                brand: String = "",
                description: String = "",
                formFactor: String? = null,
                discountPercent: Int = 15
            ) = Product(
                id = id,
                name = name,
                categoryId = categoryId,
                price = price,
                image = urls.first(),
                imageUrls = urls,
                stock = stock,
                socket = socket,
                ramType = ramType,
                tdp = tdp,
                wattage = wattage,
                brand = brand,
                description = description,
                formFactor = formFactor,
                discountPercent = discountPercent
            )

            return listOf(
                // ===== CPU: LGA1700 (Intel), AM5 & AM4 (AMD) =====
                productWithGallery(
                    id = "cpu_00",
                    name = "Intel Core i5-13400F",
                    categoryId = CPU,
                    price = 4_290_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/bo-xu-ly-intel-core-i5-gen13-13400f-tray-new_5c311948f18247af9ce57309b316ba8f.jpg",
                        "https://product.hstatic.net/1000333506/product/tai_xuong__9__476aabb4c7d345c393dca77762c78c67.jpg",
                        "https://cdn.hstatic.net/products/200000420363/1f7c62a3-3da5-422e-b1a8-bcae2bfaafc3_64acdd619fcd4fc8b2c0d970b4264f84.png"
                    ),
                    stock = 24,
                    socket = "LGA1700",
                    tdp = 65,
                    brand = "Intel",
                    description = "10 nhân 16 luồng · Turbo 4.6GHz"
                ),
                productWithGallery(
                    id = "cpu_01",
                    name = "Intel Core i5-12400F",
                    categoryId = CPU,
                    price = 2_890_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/1_3771f4a6092f486d86d838a8f7049b78_master_2e5a5265c784442c91c245333689aeab.jpg",
                        "https://cdn.hstatic.net/products/200000420363/1f7c62a3-3da5-422e-b1a8-bcae2bfaafc3_64acdd619fcd4fc8b2c0d970b4264f84.png"
                    ),
                    stock = 25,
                    socket = "LGA1700",
                    tdp = 65,
                    brand = "Intel",
                    description = "6 nhân 12 luồng · Turbo 4.4GHz"
                ),
                productWithGallery(
                    id = "cpu_02",
                    name = "Intel Core i5-13600K",
                    categoryId = CPU,
                    price = 7_490_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/tai_xuong__9__476aabb4c7d345c393dca77762c78c67.jpg",
                        "https://product.hstatic.net/1000333506/product/cpu-intel-core-i5-13600k-tray_890df851ef654efe935f2542fa4f21cf.jpg"
                    ),
                    stock = 12,
                    socket = "LGA1700",
                    tdp = 125,
                    brand = "Intel",
                    description = "14 nhân 20 luồng · Turbo 5.1GHz"
                ),
                productWithGallery(
                    id = "cpu_03",
                    name = "Intel Core i7-14700K",
                    categoryId = CPU,
                    price = 9_990_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/cpu-intel-core-i7-14700kf-tray-3.4ghz-turbo-5.6ghz-20-nhan-28-luong_8c626b950f514ed092be4d5a430f45b4.jpg",
                        "https://product.hstatic.net/1000333506/product/i7gen13-2_c296cc8ee4e54979bc1baf69b61ebcd8_1024x1024_5f3c699c77264c228763d019f7abd3a3.png",
                        "https://product.hstatic.net/1000333506/product/19-118-414-v01_c74af1d2a2b147549aa7e0dbd6ff9aff.png"
                    ),
                    stock = 8,
                    socket = "LGA1700",
                    tdp = 125,
                    brand = "Intel",
                    description = "20 nhân 28 luồng · Turbo 5.6GHz"
                ),
                productWithGallery(
                    id = "cpu_04",
                    name = "AMD Ryzen 5 7600",
                    categoryId = CPU,
                    price = 4_990_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/200000420363/tinhocngoisao.com1__11__1647c4a5__1__6c42b707740c4b86814103582d2c40da.jpg",
                        "https://product.hstatic.net/200000420363/product/tinhocngoisao.com1__11__1647c4a57c80426faaa242b9ba3c7ce5.jpg"
                    ),
                    stock = 18,
                    socket = "AM5",
                    tdp = 65,
                    brand = "AMD",
                    description = "6 nhân 12 luồng · Turbo 5.1GHz"
                ),
                productWithGallery(
                    id = "cpu_05",
                    name = "AMD Ryzen 7 7800X3D",
                    categoryId = CPU,
                    price = 10_490_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/3_62b4a585229947b39b1425c1bb190259.png",
                        "https://cdn.hstatic.net/products/200000420363/enerated_image_8q7go98q7go98q7g_e728af31a696437a88ba9876df0d9f2c_large_ec341edd67b34483852188f1195f1e7c.png",
                        "https://cdn.hstatic.net/products/200000420363/2b3d69fe-6962-4bb4-91e7-7df31904c157_cb5d072d84a84677956accf918f79e80.png"
                    ),
                    stock = 5,
                    socket = "AM5",
                    tdp = 120,
                    brand = "AMD",
                    description = "8 nhân 16 luồng · 3D V-Cache"
                ),
                productWithGallery(
                    id = "cpu_06",
                    name = "AMD Ryzen 5 5600",
                    categoryId = CPU,
                    price = 2_590_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/75-c5ec-4b7c-b99a-38d78be7ec6d_5d5e0dd3ac914b7ca493eb36fb924dd4_master_4d86d6de008545989c78cf8904bdb870.jpg",
                        "https://cdn.hstatic.net/products/1000333506/_3e4b6e75-c5ec-4b7c-b99a-38d78be7ec6d_5d5e0dd3ac914b7ca493eb36fb924dd4_fd500a3e6d24449e947a06e67f5fa31a.jpg"
                    ),
                    stock = 0,
                    socket = "AM4",
                    tdp = 65,
                    brand = "AMD",
                    description = "6 nhân 12 luồng"
                ),
                productWithGallery(
                    id = "cpu_07",
                    name = "AMD Ryzen 7 9800X3D",
                    categoryId = CPU,
                    price = 13_490_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/491963842_1076471707841612_8484886311855943902_n_a273342fecd64e4facbe58b86de89f20.jpg",
                        "https://product.hstatic.net/1000333506/product/492018471_1076471754508274_8649075375051916299_n_455d4ba294ee43378a966115901185a6.jpg",
                        "https://product.hstatic.net/1000333506/product/491354443_1076471757841607_4392419353789020633_n_5d6c844a1584432395fe895c87273e2d.jpg",
                        "https://product.hstatic.net/1000333506/product/491402964_1076471721174944_620512277850713382_n_3f5ae30d0bb94538a55e64bc4c4481d7.jpg"
                    ),
                    stock = 9,
                    socket = "AM5",
                    tdp = 120,
                    brand = "AMD",
                    description = "8 nhân 16 luồng · 2nd Gen 3D V-Cache · 5.2GHz"
                ),

                // ===== MAINBOARD: socket + chuẩn RAM + kích thước formFactor (3 - 4 góc chụp) =====
                productWithGallery(
                    id = "main_01",
                    name = "ASUS PRIME B660M-A D4",
                    categoryId = MAIN,
                    price = 2_790_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/1024_7e0cb52c742a4acdb8f9e16203657e6c.png",
                        "https://product.hstatic.net/1000333506/product/1024__4__34e877157bcb4c6d96eeac2005d26c69.png",
                        "https://product.hstatic.net/1000333506/product/1024__3__ae328d5a4956497092cd7e41e82ec9a0.png",
                        "https://product.hstatic.net/1000333506/product/1024__2__a8994bf5fc0d430fae9644c79e5943eb.png"
                    ),
                    stock = 10,
                    socket = "LGA1700",
                    ramType = "DDR4",
                    brand = "ASUS",
                    description = "mATX · 4 khe DDR4",
                    formFactor = "mATX"
                ),
                productWithGallery(
                    id = "main_02",
                    name = "MSI PRO B760M-A WIFI DDR5",
                    categoryId = MAIN,
                    price = 3_590_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/ch-chu-gigabyte-b760m-d-ddr4-1_dd2961d5468c4c6d85b21061fc028215_grande_f69df891250e4d9c9518c4bcb6addfbb.png",
                        "https://cdn.hstatic.net/products/1000333506/chu-gigabyte-b760m-d-ddr4-2_e88e7b7270414c70a1b088807198b599_1024x1024_f80feeed4e9941ce87b08ad7964f7e9e.png",
                        "https://cdn.hstatic.net/products/1000333506/z890m_gaming_x-03_8e57dd05cd344df59e6065710685904c.png"
                    ),
                    stock = 14,
                    socket = "LGA1700",
                    ramType = "DDR5",
                    brand = "MSI",
                    description = "mATX · WiFi 6E · DDR5",
                    formFactor = "mATX"
                ),
                productWithGallery(
                    id = "main_03",
                    name = "GIGABYTE Z790 AORUS ELITE AX",
                    categoryId = MAIN,
                    price = 6_490_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/z890m_gaming_x-01_d95b38255f844bb699b3105226bf1d7f.png",
                        "https://cdn.hstatic.net/products/1000333506/z890m_gaming_x-02_2f6ab487a8984b7abbbb5a08b41890d6.png",
                        "https://cdn.hstatic.net/products/1000333506/z890m_gaming_x-03_8e57dd05cd344df59e6065710685904c.png",
                        "https://cdn.hstatic.net/products/1000333506/z890m_gaming_x-04_54f05ce6e63e46b091bfaff5dd2e1240.png"
                    ),
                    stock = 6,
                    socket = "LGA1700",
                    ramType = "DDR5",
                    brand = "GIGABYTE",
                    description = "ATX · Hỗ trợ ép xung",
                    formFactor = "ATX"
                ),
                productWithGallery(
                    id = "main_04",
                    name = "ASUS TUF GAMING B650M-PLUS WIFI",
                    categoryId = MAIN,
                    price = 4_590_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/imgi_56_asrock-b650m-pro-rs-socket-am5-h1_bd2f0873cfef4402947cb6b1919af12a.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_88_asrock-b650m-pro-rs-socket-am5-h2_3a4c78376e96402e97b27803bcc1ee8e.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_90_asrock-b650m-pro-rs-socket-am5-h4_2b29471404b64a3eab640d905d1f4b64.jpg"
                    ),
                    stock = 9,
                    socket = "AM5",
                    ramType = "DDR5",
                    brand = "ASUS",
                    description = "mATX · WiFi 6 · AM5",
                    formFactor = "mATX"
                ),
                productWithGallery(
                    id = "main_05",
                    name = "MSI MAG X670E TOMAHAWK WIFI",
                    categoryId = MAIN,
                    price = 7_290_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/x670e_steel_legend_l1__76068349e827442692c198f411407944.png",
                        "https://cdn.hstatic.net/products/1000333506/x670e_steel_legend_l6__9e299c2b97c040b882617dbeca0c14ee.png",
                        "https://cdn.hstatic.net/products/1000333506/x670e_steel_legend_l7__9d243c29062d4dd492e3fa11f3beafae.png",
                        "https://cdn.hstatic.net/products/1000333506/x670e_steel_legend_l5__d47e2e2a672944c58639b9dfbfcb7f53.png"
                    ),
                    stock = 4,
                    socket = "AM5",
                    ramType = "DDR5",
                    brand = "MSI",
                    description = "ATX · PCIe 5.0 · AM5",
                    formFactor = "ATX"
                ),
                productWithGallery(
                    id = "main_06",
                    name = "MSI B550M PRO-VDH WIFI",
                    categoryId = MAIN,
                    price = 2_190_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/imgi_5_mainboard-asrock-b550m-pro-a-1_0e4f15f86c75451cad7f9223dcb332ba.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_6_mainboard-asrock-b550m-pro-a-2_2842c375172f42b3b5a756c5c8cdf50c.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_8_mainboard-asrock-b550m-pro-a-4_ce4dc37df7354b578674a91d4163db93.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_9_mainboard-asrock-b550m-pro-a-5_3e54626ca7b04e51af11e984c74c3d44.jpg"
                    ),
                    stock = 11,
                    socket = "AM4",
                    ramType = "DDR4",
                    brand = "MSI",
                    description = "mATX · AM4",
                    formFactor = "mATX"
                ),

                // ===== RAM: DDR4 & DDR5 =====
                productWithGallery(
                    id = "ram_00",
                    name = "Kingston Fury Beast 16GB DDR4 3200MHz",
                    categoryId = RAM,
                    price = 890_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/html-6_4dd1420bed994671a7c67d37b0087255.jpeg",
                        "https://product.hstatic.net/1000333506/product/product_404109-600x375_cb9f9f09e6f44c27b933b15bc367827b.png"
                    ),
                    stock = 8,
                    ramType = "DDR4",
                    brand = "Kingston",
                    description = "1x16GB · 3200MHz"
                ),
                productWithGallery(
                    id = "ram_01",
                    name = "Kingston FURY Beast 16GB (2x8GB) DDR4 3200",
                    categoryId = RAM,
                    price = 1_090_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/01_evo_spear_front_ab82489667fe4802be84ac8eec9aa6af_master_e00aa41a5a34458d8cf92543456efb7a.png",
                        "https://product.hstatic.net/1000333506/product/01_evo_spear_sc_package_ca258affe6d2427cb1fe3a00face6d5d_master_308df73eb1d74d279122cbb01db4355d.png"
                    ),
                    stock = 30,
                    ramType = "DDR4",
                    brand = "Kingston",
                    description = "Kit 2x8GB · 3200MHz"
                ),
                productWithGallery(
                    id = "ram_02",
                    name = "Corsair Vengeance LPX 32GB (2x16GB) DDR4 3200",
                    categoryId = RAM,
                    price = 2_090_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/gi_106_ram-pc-corsair-vengeance-16gb-5200mhz-ddr5-cmk16gx5m1b5200c40-1_49ed9fa072944deca5098b26fb0456f7.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_43_cmk32gx5m2a4800c34-gallery-vengeance-ddr5-blk-03_09ab4b5731214f45b794fefff36e920b.png",
                        "https://cdn.hstatic.net/products/1000333506/imgi_105_ram-pc-corsair-vengeance-16gb-5200mhz-ddr5-cmk16gx5m1b5200c40_b5918c353ad24a2fa56be214a9d42407.jpg"
                    ),
                    stock = 15,
                    ramType = "DDR4",
                    brand = "Corsair",
                    description = "Kit 2x16GB · 3200MHz"
                ),
                productWithGallery(
                    id = "ram_03",
                    name = "Kingston FURY Beast 16GB DDR5 5600MHz",
                    categoryId = RAM,
                    price = 1_490_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/imgi_105_ram-pc-corsair-vengeance-16gb-5200mhz-ddr5-cmk16gx5m1b5200c40_b5918c353ad24a2fa56be214a9d42407.jpg",
                        "https://cdn.hstatic.net/products/1000333506/gi_106_ram-pc-corsair-vengeance-16gb-5200mhz-ddr5-cmk16gx5m1b5200c40-1_49ed9fa072944deca5098b26fb0456f7.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_43_cmk32gx5m2a4800c34-gallery-vengeance-ddr5-blk-03_09ab4b5731214f45b794fefff36e920b.png"
                    ),
                    stock = 22,
                    ramType = "DDR5",
                    brand = "Kingston",
                    description = "1x16GB · 5600MHz"
                ),
                productWithGallery(
                    id = "ram_04",
                    name = "G.Skill Trident Z5 RGB 32GB (2x16GB) DDR5 6000",
                    categoryId = RAM,
                    price = 3_290_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/imgi_27_ram-f5-6000j3636f16gx1-tz5rw-4_752b962dd0174740acef30a2332de30d.jpg",
                        "https://cdn.hstatic.net/products/1000333506/skill-trident-z5-rgb-16gb-ddr5-6000mhz-f5-6000j3636f16gx1-tz5rw_1___1__7376f5bb98ba4cf5a7a1ab2cda26f172.png",
                        "https://cdn.hstatic.net/products/1000333506/pc-gskill-trident-z5-rgb-16gb-ddr5-6000mhz-f5-6000j3636f16gx1-tz5rw_1__8a95623e10c04c7881957fe0a8bdd06b.png"
                    ),
                    stock = 9,
                    ramType = "DDR5",
                    brand = "G.Skill",
                    description = "Kit 2x16GB · RGB · 6000MHz"
                ),
                productWithGallery(
                    id = "ram_05",
                    name = "TeamGroup T-Force Delta 32GB DDR5 6400",
                    categoryId = RAM,
                    price = 2_990_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/dual_01_c570841dcd4649c7918f5fbf59df7ae4.png",
                        "https://cdn.hstatic.net/products/1000333506/04_f003267790084b7a87147bacf5b4e599.png",
                        "https://cdn.hstatic.net/products/1000333506/03_a898b9e2a28c49488efdaf4f3603bf57.png",
                        "https://cdn.hstatic.net/products/1000333506/02_73ea3c571a7649dda17e5dbd211c2366.png"
                    ),
                    stock = 0,
                    ramType = "DDR5",
                    brand = "TeamGroup",
                    description = "Kit 2x16GB · 6400MHz"
                ),

                // ===== VGA: 3 - 4 góc chụp thực tế (mặt trước, góc nghiêng, hộp, cổng kết nối) =====
                productWithGallery(
                    id = "vga_05",
                    name = "Card đồ họa ASUS ROG Strix GeForce RTX 4060 Ti 8GB GDDR6",
                    categoryId = VGA,
                    price = 12_890_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/imgi_9_fwebp__5__a525d7f1d5074d8f8b1a2e11b5daccbe_237081cb1ff74a93a3db37c89d60237b.png",
                        "https://cdn.hstatic.net/products/1000333506/imgi_10_fwebp__6__149b0a8dcb2c4c6a9fab669ebd189fe7_76b39507502a47adb343cc865200023d.png",
                        "https://cdn.hstatic.net/products/1000333506/imgi_361_v.5070.12g.as.dual.oc.evo212_abc2f7f9ef8d4db4b6e50882515ef6a2_9ece8bdeb71d4aad92776323e8a0b702.png"
                    ),
                    stock = 30,
                    tdp = 160,
                    brand = "ASUS",
                    description = "ROG-STRIX-RTX4060TI-O8G-GAMING · 3 quạt Axial-tech · DLSS 3",
                    discountPercent = 11
                ),
                productWithGallery(
                    id = "vga_01",
                    name = "GIGABYTE RTX 4060 WINDFORCE OC 8GB",
                    categoryId = VGA,
                    price = 8_490_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/orce-rtx-4060-windforce-oc-8g-1_9e431e9bf58e401fa7d61c09d26bcdf1_large_ea9a92477d6046eca4d68f41b5bd08ef.png",
                        "https://product.hstatic.net/1000333506/product/orce-rtx-4060-windforce-oc-8g-3_374d23443ff0443fb5888de5232348f5_large_b19b4c4e8d244aa1b2302ec504c01eaf.png",
                        "https://product.hstatic.net/1000333506/product/orce-rtx-4060-windforce-oc-8g-5_6aba4affe9d54cb2b56a0176a6c31074_large_d6c47ed4a01949f39f312dff496b7705.png",
                        "https://product.hstatic.net/1000333506/product/orce-rtx-4060-windforce-oc-8g-2_3a724b5b1eaa4609b5a702d87eb1e657_large_3c45a9d0c00d4a459b4cf960564003c0.png"
                    ),
                    stock = 16,
                    tdp = 115,
                    brand = "GIGABYTE",
                    description = "8GB GDDR6 · DLSS 3"
                ),
                productWithGallery(
                    id = "vga_02",
                    name = "ASUS DUAL RTX 4070 SUPER 12GB",
                    categoryId = VGA,
                    price = 16_990_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/e_rtx__4070_windforce_2x_oc_v2_12g-01_fc129ebeb3984cbe9d0e73a17403a4a5_b883e156787c4c30bff6d946e49715f0.png",
                        "https://cdn.hstatic.net/products/1000333506/4070_windforce_2x_oc_v2_12g-04_260b2fd3a21d45ab8628e5a5a3299e6b_master_116eefdada74422ca0e7adc8471f1d02.png",
                        "https://cdn.hstatic.net/products/1000333506/4070_windforce_2x_oc_v2_12g-08_9cde2895c22b4469aa7b23d08da2bb56_master_ebc3649d541e45b9a17170c2fd6aed09.png"
                    ),
                    stock = 7,
                    tdp = 220,
                    brand = "ASUS",
                    description = "12GB GDDR6X"
                ),
                productWithGallery(
                    id = "vga_03",
                    name = "Sapphire PULSE RX 7800 XT 16GB",
                    categoryId = VGA,
                    price = 13_490_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/w80__2__267f36305afd4d218d8c7facde078bf2.png",
                        "https://product.hstatic.net/1000333506/product/w800_a0bb6a2e52264ccd9a02afbe5d3f94b8.png",
                        "https://product.hstatic.net/1000333506/product/w80_6f090d0d178a437ebb07e19f420f2dd4.png",
                        "https://product.hstatic.net/1000333506/product/w692_4bb8976d132f4bd78cf8a22e1fec72f2.png"
                    ),
                    stock = 6,
                    tdp = 263,
                    brand = "Sapphire",
                    description = "16GB GDDR6"
                ),
                productWithGallery(
                    id = "vga_04",
                    name = "MSI RTX 4090 GAMING X TRIO 24GB",
                    categoryId = VGA,
                    price = 52_990_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/h732_72bc8fc488244ef88fe6507164d29c08.png",
                        "https://product.hstatic.net/1000333506/product/h732__6__f1fe83ab651b4055b64b07c6b70680a3.png",
                        "https://product.hstatic.net/1000333506/product/h732__5__0e7bf821f26543a48dd59e753cb00ac1.png",
                        "https://product.hstatic.net/1000333506/product/h732__4__782648fdaae645bf94bc95d07a5393bb.png"
                    ),
                    stock = 2,
                    tdp = 450,
                    brand = "MSI",
                    description = "24GB GDDR6X · Flagship"
                ),
                productWithGallery(
                    id = "vga_06",
                    name = "Card đồ họa ASUS ROG Astral GeForce RTX 5090 32GB GDDR7 OC",
                    categoryId = VGA,
                    price = 68_990_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/og_astral_geforce_rtx_5090_edition_20_0f7c3fe58b594c8d91c0d62da45ff449_995ebfebe8654e8baf60e4fab530cb26.jpg",
                        "https://cdn.hstatic.net/products/1000333506/og_astral_geforce_rtx_5090_edition_20_3f2cce41027e4ffabb57af396f5983b0_8e2360f4a47d465eb05d4e29d428aeec.jpg",
                        "https://cdn.hstatic.net/products/1000333506/og_astral_geforce_rtx_5090_edition_20_4d0fcf96685c49f49036ddfce01b9656_327c2fcd9fe54ff684c85dcd50a52f67.jpg",
                        "https://cdn.hstatic.net/products/1000333506/og_astral_geforce_rtx_5090_edition_20_7c96ed724c9c4848babc98f06d5c8112_958b66a4a7dc4ee3a572a0be984d29ab.jpg"
                    ),
                    stock = 5,
                    tdp = 575,
                    brand = "ASUS",
                    description = "32GB GDDR7 · Blackwell · DLSS 4 · 4 quạt Axial-tech · PCIe 5.0",
                    discountPercent = 8
                ),
                productWithGallery(
                    id = "vga_07",
                    name = "Card đồ họa MSI GeForce RTX 5080 GAMING TRIO OC 16GB GDDR7",
                    categoryId = VGA,
                    price = 35_990_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/imgi_26_p05809_bigimage_71069fdb3f82b8d7_ec29adb771154dee889a75692410d913.png",
                        "https://cdn.hstatic.net/products/1000333506/imgi_25_p05809_bigimage_83669fdb3f989127_c31331d46b8649c595f6f542d41c140c.png",
                        "https://cdn.hstatic.net/products/1000333506/imgi_22_p05809_bigimage_145669fdb4026fefd_0391020b12444364a5d1aa0dc8f01469.png",
                        "https://cdn.hstatic.net/products/1000333506/imgi_18_p05809_bigimage_47269fdb408edbac_ac0b7343c9b24d16a86a9d46f7db8abf.png"
                    ),
                    stock = 8,
                    tdp = 360,
                    brand = "MSI",
                    description = "16GB GDDR7 · Blackwell · DLSS 4 · PCIe 5.0",
                    discountPercent = 10
                ),
                productWithGallery(
                    id = "vga_08",
                    name = "Card đồ họa GIGABYTE GeForce RTX 5070 Ti EAGLE OC 16GB GDDR7",
                    categoryId = VGA,
                    price = 24_990_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/-vga-palit-rtx-5070-ti-gamingpro-s-oc-16gb-gddr7_20251022125255_6_main_5bd5d81f31704b63803b5b4ff6b585a4.jpg",
                        "https://cdn.hstatic.net/products/1000333506/13569-vga-palit-rtx-5070-ti-gamingpro-s-oc-16gb-gddr7_20251022125255_5_9def253c1f1c438691b02c58f0dde9d5.jpg",
                        "https://cdn.hstatic.net/products/1000333506/13569-vga-palit-rtx-5070-ti-gamingpro-s-oc-16gb-gddr7_20251022125255_3_326e208687b7471a93631d63134472b7.jpg"
                    ),
                    stock = 11,
                    tdp = 300,
                    brand = "GIGABYTE",
                    description = "16GB GDDR7 · Blackwell · DLSS 4",
                    discountPercent = 10
                ),
                productWithGallery(
                    id = "vga_09",
                    name = "Card đồ họa ASUS TUF Gaming GeForce RTX 5070 12GB GDDR7",
                    categoryId = VGA,
                    price = 18_490_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/imgi_361_v.5070.12g.as.dual.oc.evo212_abc2f7f9ef8d4db4b6e50882515ef6a2_9ece8bdeb71d4aad92776323e8a0b702.png",
                        "https://cdn.hstatic.net/products/1000333506/15_v.5070.12g.as.dual.oc.evo20_f541b36d264b4a7d96ac546aca7cdbb1_master_c07433586b294ffc92e9baa18c88527d.png",
                        "https://cdn.hstatic.net/products/1000333506/11_v.5070.12g.as.dual.oc.evo16_db950abaa67d40bbb8126e1237d92d4a_master_8834d7331e6b4154bbd40e490c66b8f3.png",
                        "https://cdn.hstatic.net/products/1000333506/13_v.5070.12g.as.dual.oc.evo19_fab61dacdd2e4d3f983c40240c0930c9_master_26b1cc3d50ec4a90a339dd534cc7f588.png"
                    ),
                    stock = 14,
                    tdp = 250,
                    brand = "ASUS",
                    description = "12GB GDDR7 · Blackwell · DLSS 4",
                    discountPercent = 12
                ),

                // ===== SSD =====
                productWithGallery(
                    id = "ssd_00",
                    name = "Kingston NV2 500GB NVMe",
                    categoryId = SSD,
                    price = 1_090_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/an-trong-ssd-kingston-nv2-500gb-pcie-gen4x4-nvme-m.2-snv2s-500g-115545_3c68b62190da41d2b059d6507b3cc206.jpg",
                        "https://product.hstatic.net/1000333506/product/an-trong-ssd-kingston-nv2-500gb-pcie-gen4x4-nvme-m.2-snv2s-500g-115546_f485098af38d4e3bab3d730f06b27220.jpg",
                        "https://product.hstatic.net/1000333506/product/an-trong-ssd-kingston-nv2-500gb-pcie-gen4x4-nvme-m.2-snv2s-500g-115545_544cc9a0c7354a4bb35a1e82f42dde40.jpg"
                    ),
                    stock = 5,
                    brand = "Kingston",
                    description = "NVMe · PCIe 4.0"
                ),
                productWithGallery(
                    id = "ssd_01",
                    name = "Samsung 980 500GB NVMe",
                    categoryId = SSD,
                    price = 1_190_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/untitled_de7ba0384f434ce585c95a057464011d.png",
                        "https://product.hstatic.net/1000333506/product/untitled_b228dd48af974b978cf0ed1781b5a858.png"
                    ),
                    stock = 20,
                    brand = "Samsung",
                    description = "M.2 PCIe 3.0"
                ),
                productWithGallery(
                    id = "ssd_02",
                    name = "Kingston NV2 1TB NVMe",
                    categoryId = SSD,
                    price = 1_490_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/200000420363/ss.1t.kt.sx1000r1_cc3e4d0d031e42859970a9b5601d4d16.png",
                        "https://cdn.hstatic.net/products/200000420363/ss.1t.kt.sx1000r2_4cabe5adb1f44b16bc4cd09134045405.png"
                    ),
                    stock = 25,
                    brand = "Kingston",
                    description = "M.2 PCIe 4.0"
                ),
                productWithGallery(
                    id = "ssd_03",
                    name = "WD Black SN770 1TB NVMe",
                    categoryId = SSD,
                    price = 1_890_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/ssd-wd-black-sn770-pcie-gen4-x4-nvme-m-2-1tb-wds100t3x0e__2__09aed686001b448eb648f01ce855533b.jpg",
                        "https://product.hstatic.net/1000333506/product/-nvme-m-2-500gb-wds500g3x0e-2-2f7625bc-7c9d-4e03-b024-db56175c2f8a__1__bb7f53530bf749fca7c9af3f5675062d.jpg",
                        "https://product.hstatic.net/1000333506/product/en4-x4-nvme-m-2-500gb-wds500g3x0e-b058273a-af63-4053-ac31-83b41eb593a2_75f24b49a7904dc796ba92b73e8be74f.jpg",
                        "https://product.hstatic.net/1000333506/product/ssd-wd-black-sn770-pcie-gen4-x4-nvme-m-2-1tb-wds100t3x0e_e978861a97354c6cbba83ff2dd2cd110.jpg"
                    ),
                    stock = 13,
                    brand = "WD",
                    description = "M.2 PCIe 4.0 · 5150MB/s"
                ),
                productWithGallery(
                    id = "ssd_04",
                    name = "Samsung 990 PRO 2TB NVMe",
                    categoryId = SSD,
                    price = 4_490_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/ung-990-pro-heatsink-1tb-pcie-gen-4.0-x4-nvme-2.0-mz-v9p1t0cw-hinh-2-1_ec0e31e841ba4275870f5f2abab1513a.jpg",
                        "https://product.hstatic.net/1000333506/product/0-pro-heatsink-2tb-pcie-gen-4.0-x4-nvme-2.0-mz-v9p2t0cw-hinh-1-300x300_faba51bbc8cc4f0982d16a9cb62b5139.jpg"
                    ),
                    stock = 5,
                    brand = "Samsung",
                    description = "M.2 PCIe 4.0 · 7450MB/s"
                ),

                // ===== PSU =====
                productWithGallery(
                    id = "psu_01",
                    name = "Xigmatek X-Power III 450W",
                    categoryId = PSU,
                    price = 690_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/8099_4ad9a7de0bd344b58de7bfe80814910d.jpg",
                        "https://product.hstatic.net/1000333506/product/8102_bc26f97a06f54526b19f5816f23f561e.png",
                        "https://product.hstatic.net/1000333506/product/8100_3ab729f0a6784deea8584c03c24e9d23.png"
                    ),
                    stock = 20,
                    wattage = 450,
                    brand = "Xigmatek",
                    description = "80 Plus"
                ),
                productWithGallery(
                    id = "psu_02",
                    name = "Cooler Master MWE 550 Bronze V2",
                    categoryId = PSU,
                    price = 1_190_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/mwe-gold-1250-v2-full-modular-gallery-1-image_58e003c8702746f1a635635b365d1fa9.png",
                        "https://product.hstatic.net/1000333506/product/mwe-gold-1250-v2-full-modular-gallery-7-image_ffd6a0298ee447ec90c88823797eb4ff.png",
                        "https://product.hstatic.net/1000333506/product/mwe-gold-1250-v2-full-modular-gallery-6-image_a4d322fa51ad4051b2ff31183b13fc56.png"
                    ),
                    stock = 17,
                    wattage = 550,
                    brand = "Cooler Master",
                    description = "80 Plus Bronze"
                ),
                productWithGallery(
                    id = "psu_03",
                    name = "Corsair CX650 650W",
                    categoryId = PSU,
                    price = 1_590_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/b529d89c90f3d55b10552cf867d04b07_f34bdab9e61545ca9c69e6e4a96cd5b3.jpg",
                        "https://product.hstatic.net/1000333506/product/cp-9020122-na-cx650_004_482b767d3a3d45599d08ce31ce05941e.png"
                    ),
                    stock = 12,
                    wattage = 650,
                    brand = "Corsair",
                    description = "80 Plus Bronze"
                ),
                productWithGallery(
                    id = "psu_04",
                    name = "MSI MAG A750GL PCIE5 750W",
                    categoryId = PSU,
                    price = 2_190_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/nguon-msi-mag-a750gl-pcie5-3_2ac1a70e870740049b7addd973866d6c_master_4c57a22e71514ae09c7e25e5ca9d7a28.jpg",
                        "https://product.hstatic.net/1000333506/product/nguon-msi-mag-a750gl-pcie5_51128ec3fdfd4f83a17a1e1eeeb72822_master_5c6a28054f5b4972b9f26f6523044d55.jpg",
                        "https://product.hstatic.net/1000333506/product/nguon-msi-mag-a750gl-pcie5-2_a887cfd054824727ab57dec4d3017fe7_master_c5d9ea8133134799b20fd52b3007d55c.jpg"
                    ),
                    stock = 10,
                    wattage = 750,
                    brand = "MSI",
                    description = "80 Plus Gold · ATX 3.0"
                ),
                productWithGallery(
                    id = "psu_05",
                    name = "Corsair RM850e 850W",
                    categoryId = PSU,
                    price = 3_090_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/tai_xuong__3__3e6f4c54b400402dab9b88a9580ab3be_48c60c985a6549c4ad1d0650de4d4010.png",
                        "https://product.hstatic.net/1000333506/product/tai_xuong__4__c5842ae877844536b3ed1355b6a0ec99_master_d0b49da1b75e4a65b5cb433965fb6763.png",
                        "https://product.hstatic.net/1000333506/product/tai_xuong__2__3727406fd92141b9ae414e6996bc367d_master_cbfdfb3f1be14b21af50d9520902b47d.png",
                        "https://product.hstatic.net/1000333506/product/tai_xuong__1__f0e88b86934a4d45bdd5226a6354fa38_master_19f22f1779f94837bab7bb4c85425cc0.png"
                    ),
                    stock = 6,
                    wattage = 850,
                    brand = "Corsair",
                    description = "80 Plus Gold · Full Modular"
                ),
                productWithGallery(
                    id = "psu_06",
                    name = "Seasonic FOCUS GX-1000 1000W",
                    categoryId = PSU,
                    price = 4_590_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/imgi_52_09_49764b2c65794e45bb28a4aaf1ebd2d8.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_48_05_69f8aae37c74481a8cb344a9f09a4b98.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_49_06_62e09068f92d4a858c7d9d92dc61fe74.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_50_07_d97a7789e0c34055b8b48eb163e00a83.jpg"
                    ),
                    stock = 3,
                    wattage = 1000,
                    brand = "Seasonic",
                    description = "80 Plus Gold · Full Modular"
                ),
                productWithGallery(
                    id = "psu_07",
                    name = "Corsair HX1200i 1200W 80 Plus Platinum ATX 3.1",
                    categoryId = PSU,
                    price = 6_990_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/may-tinh-corsair-hx1200i-shift-1200w-80-plus-platinum-cp-9020267-na-10_6e96e3ffaf7240bb840be1e6dd051e7a.jpg",
                        "https://cdn.hstatic.net/products/1000333506/may-tinh-corsair-hx1200i-shift-1200w-80-plus-platinum-cp-9020267-na-04_c5f51067cb51467b8312a4168bf8573d.jpg",
                        "https://cdn.hstatic.net/products/1000333506/may-tinh-corsair-hx1200i-shift-1200w-80-plus-platinum-cp-9020267-na-05_9554ce6405704e749148098d12ca08a1.jpg",
                        "https://cdn.hstatic.net/products/1000333506/may-tinh-corsair-hx1200i-shift-1200w-80-plus-platinum-cp-9020267-na-09_2e2849a1c4f04827852183581df64cea.jpg"
                    ),
                    stock = 6,
                    wattage = 1200,
                    brand = "Corsair",
                    description = "80 Plus Platinum · ATX 3.1 PCIe 5.1 (Chuẩn RTX 5090)"
                ),

                // ===== CASE: 2 - 4 góc chụp thực tế =====
                productWithGallery(
                    id = "case_00",
                    name = "Montech AIR 100 ARGB (Mini Tower mATX)",
                    categoryId = CASE,
                    price = 1_150_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/imgi_5_vo-case-montech-xr-wood-black-white-14_dbaaecfd18c9487e81b01d38b58ff480.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_13_vo-case-montech-xr-wood-black-white-12_e12908368362486bb5efe993770ac6a3.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_14_vo-case-montech-xr-wood-black-white-3_027435ae10dc4b449a1224a214d07465.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_15_vo-case-montech-xr-wood-black-white-1_181bb716e603454ea53cc712e35df044.jpg"
                    ),
                    stock = 12,
                    brand = "Montech",
                    description = "Mini Tower · Chỉ lắp vừa mATX",
                    formFactor = "mATX"
                ),
                productWithGallery(
                    id = "case_01",
                    name = "Xigmatek Gaming X 3FX",
                    categoryId = CASE,
                    price = 890_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/z5182696005608_7d4fa8889eb52e6b15d0b786bdd4f0e2_6112a04d06864af381cf55acd1b00c0d.jpg",
                        "https://product.hstatic.net/1000333506/product/z5182696322063_706d4bdd8999f628bab51c720e02d633_bf219ac1cfc048cc9bbd45a841257cd3.jpg"
                    ),
                    stock = 20,
                    brand = "Xigmatek",
                    description = "Mid Tower · Hỗ trợ ATX & mATX",
                    formFactor = "ATX,mATX"
                ),
                productWithGallery(
                    id = "case_02",
                    name = "NZXT H5 Flow",
                    categoryId = CASE,
                    price = 2_190_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/imgi_15_250-6865-nzxt-h5-flow-rgb-2024-black-1_26e619ccbab64e2ebcce8f1605d4cd86.jpg",
                        "https://product.hstatic.net/1000333506/product/z6733239277034_4c3248ca06a3ee4bcaa2c9015ed208cd_21dec400285143adbb858c9b1ca4af9c.jpg",
                        "https://product.hstatic.net/1000333506/product/z6733240417151_39d5006756d06ff09f8542a2cb42530a_4f315c4b6da2471799931ecda037170f.jpg",
                        "https://product.hstatic.net/1000333506/product/z6733240198035_6f5fd95c53050648c6288093bae16763_91608b7e671546eca8cbe7e6a393d66e.jpg"
                    ),
                    stock = 8,
                    brand = "NZXT",
                    description = "Mid Tower · Hỗ trợ ATX & mATX",
                    formFactor = "ATX,mATX"
                ),
                productWithGallery(
                    id = "case_03",
                    name = "Lian Li O11 Dynamic EVO",
                    categoryId = CASE,
                    price = 3_890_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/o11dergb-000_c01a267e5f2240fba0eaebaec6182f43.jpg",
                        "https://product.hstatic.net/1000333506/product/o11dergb-wht-1-510x510_f5c258c3ac6949789123fbfb6d8382e7.jpg",
                        "https://product.hstatic.net/1000333506/product/o11dergb-wht-5_3d684e7c9e98452eaae2cca6ad5d65cd.jpg",
                        "https://product.hstatic.net/1000333506/product/o11dergb-wht-3_e116971da7e54935977d195eae38fec6.jpg"
                    ),
                    stock = 4,
                    brand = "Lian Li",
                    description = "Mid Tower · Kính cường lực ATX/mATX",
                    formFactor = "ATX,mATX"
                ),

                // ===== TẢN NHIỆT (COOLER): 4 góc chụp thực tế =====
                productWithGallery(
                    id = "cooler_01",
                    name = "Cooler Master Hyper 212 Black",
                    categoryId = COOLER,
                    price = 590_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/72283_212_v3__3__3a2a4000f6844f0389f320a7da216f24.jpg",
                        "https://product.hstatic.net/1000333506/product/72283_hyper_212_v3__2__d6c41a62fe264b82a8693432772c88c0.jpg",
                        "https://product.hstatic.net/1000333506/product/72283_hyper_212_v3__1__767b476a7a144eb196fd58587b67bf93.jpg",
                        "https://product.hstatic.net/1000333506/product/72283_212_v3__2__ffa4d61754cc4a0294c3a15b57457c80.jpg"
                    ),
                    stock = 15,
                    socket = "LGA1700,AM4",
                    brand = "Cooler Master",
                    description = "Tản khí 4 ống đồng"
                ),
                productWithGallery(
                    id = "cooler_02",
                    name = "Deepcool AK400",
                    categoryId = COOLER,
                    price = 690_000,
                    urls = listOf(
                        "https://cdn.hstatic.net/products/1000333506/imgi_46_24829-cpu-deepcool-ak400-1_4350e38a58d54b6da33f2a5937383861.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_48_24829-cpu-deepcool-ak400-3_cbfebb705ad1488d9203ad8378fb7532.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_47_24829-cpu-deepcool-ak400-2_f8e37e04fbf44997a04e9b2dc15ad2f3.jpg",
                        "https://cdn.hstatic.net/products/1000333506/imgi_51_24829-cpu-deepcool-ak400-6_5e0ba1e044c844048449788b0ca9ffac.jpg"
                    ),
                    stock = 18,
                    socket = "LGA1700,AM5,AM4",
                    brand = "Deepcool",
                    description = "Tản khí TDP 220W"
                ),
                productWithGallery(
                    id = "cooler_03",
                    name = "Thermalright Peerless Assassin 120 SE",
                    categoryId = COOLER,
                    price = 890_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/72072_thermalright_peerless_assassin_120_se_argb__2__9e7d148d7f1d4bc7a10d92da2cfb234b.jpg",
                        "https://product.hstatic.net/1000333506/product/120_72072_thermalright_peerless_assassin_120_se_argb__3__0f62a68b17e64ca2ba5710fb90c74e73.jpg",
                        "https://product.hstatic.net/1000333506/product/120_72072_thermalright_peerless_assassin_120_se_argb__4__e85c185fd9534c8399b9086e83248785.jpg",
                        "https://product.hstatic.net/1000333506/product/72072_thermalright_peerless_assassin_120_se_argb__4__da7a27d0c27e4515915ea43a4b2a06d6.jpg"
                    ),
                    stock = 10,
                    socket = "LGA1700,AM5,AM4",
                    brand = "Thermalright",
                    description = "Tản khí tháp đôi"
                ),
                productWithGallery(
                    id = "cooler_04",
                    name = "NZXT Kraken 240 RGB",
                    categoryId = COOLER,
                    price = 3_290_000,
                    urls = listOf(
                        "https://product.hstatic.net/1000333506/product/01_kraken_plus_rgb_240_black_a63317e9-8069-425a-aeae-1820b5501007_6d7d9c0845a64da3aee54372522a6c09.png",
                        "https://product.hstatic.net/1000333506/product/cooling_krakenplus240_rgb_bk_carousel_f03_en_a9914c1da86a4425a979781eeebd1c0f.png",
                        "https://product.hstatic.net/1000333506/product/cooling_krakenplus240_rgb_bk_carousel_f04_en_523074df93ea412b9f227333cc0a102c.png",
                        "https://product.hstatic.net/1000333506/product/cooling_krakenplus240_rgb_bk_carousel_f02_en_1599327d4fcc4e1d9f91933510cfbc77.png"
                    ),
                    stock = 5,
                    socket = "LGA1700,AM5",
                    brand = "NZXT",
                    description = "Tản nước AIO 240mm"
                )
            )
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Dữ liệu
    // ---------------------------------------------------------------------------------------------

    private val allProducts: List<Product>
        get() = CartRepository.products.value.ifEmpty { getMockProducts() }

    private val categoryTemplates: List<BuildCategory> = listOf(
        BuildCategory(CPU, "Vi xử lý (CPU)", R.drawable.ic_cpu, isRequired = true, nameRes = R.string.category_cpu),
        BuildCategory(MAIN, "Bo mạch chủ (Mainboard)", R.drawable.ic_mainboard, isRequired = true, nameRes = R.string.category_main),
        BuildCategory(RAM, "Bộ nhớ RAM", R.drawable.ic_ram, isRequired = true, nameRes = R.string.category_ram),
        BuildCategory(VGA, "Card đồ họa (VGA)", R.drawable.ic_vga, isRequired = false, nameRes = R.string.category_vga),
        BuildCategory(SSD, "Ổ cứng SSD", R.drawable.ic_ssd, isRequired = true, nameRes = R.string.category_ssd),
        BuildCategory(PSU, "Nguồn máy tính (PSU)", R.drawable.ic_psu, isRequired = true, nameRes = R.string.category_psu),
        BuildCategory(CASE, "Vỏ máy (Case)", R.drawable.ic_case, isRequired = false, nameRes = R.string.category_case),
        BuildCategory(COOLER, "Tản nhiệt CPU", R.drawable.ic_cooler, isRequired = false, nameRes = R.string.category_cooler)
    )

    private var selections: Map<String, Product> = emptyMap()
    private var suggestionTrigger: Product? = null

    private val _uiState = MutableStateFlow(BuildPcUiState())
    val uiState: StateFlow<BuildPcUiState> = _uiState.asStateFlow()

    private val _events = Channel<BuildPcEvent>(Channel.BUFFERED)
    val events: Flow<BuildPcEvent> = _events.receiveAsFlow()

    init {
        restoreState()
        recalculate()
    }

    // ---------------------------------------------------------------------------------------------
    // Hành động từ UI
    // ---------------------------------------------------------------------------------------------

    fun onChooseClicked(categoryId: String) {
        val category = _uiState.value.categories.find { it.id == categoryId } ?: return
        _events.trySend(
            BuildPcEvent.OpenPicker(
                category = category,
                products = getCompatibleProducts(categoryId),
                hints = getFilterHints(categoryId)
            )
        )
    }

    fun selectProduct(product: Product) {
        if (!product.inStock) {
            _events.trySend(BuildPcEvent.OutOfStock(product))
            return
        }
        if (selections[product.categoryId]?.id == product.id) return

        val (resolved, removed) = resolveConflicts(
            current = selections + (product.categoryId to product),
            keepCategoryId = product.categoryId
        )
        selections = resolved

        // Mọi linh kiện vừa chọn đều kích hoạt danh sách gợi ý tương thích đi kèm
        suggestionTrigger = product

        recalculate()
        _events.trySend(BuildPcEvent.ProductSelected(product, removed))
    }

    fun removeProduct(categoryId: String) {
        val removed = selections[categoryId] ?: return
        selections = selections - categoryId

        if (suggestionTrigger?.categoryId == categoryId) {
            suggestionTrigger = selections[MAIN] ?: selections[CPU]
        }

        recalculate()
        _events.trySend(BuildPcEvent.ProductRemoved(removed))
    }

    fun resetBuild() {
        selections = emptyMap()
        suggestionTrigger = null
        recalculate()
    }

    /**
     * Điền nhanh cấu hình mẫu 1 chạm (Preset PC Build) theo ngân sách/nhu cầu.
     */
    fun applyPresetBuild(presetType: String) {
        val (presetName, targetIds) = when (presetType) {
            PRESET_OFFICE -> "PC Văn phòng (~8.5tr)" to
                listOf("cpu_01", "main_01", "ram_00", "ssd_00", "psu_02", "case_01")
            PRESET_GAMING -> "PC Gaming Esport (~21.5tr)" to
                listOf("cpu_00", "main_02", "ram_03", "vga_01", "ssd_02", "psu_03", "case_02", "cooler_02")
            else -> "PC Đồ họa / Stream 2K (~45tr)" to
                listOf("cpu_05", "main_04", "ram_04", "vga_02", "ssd_04", "psu_05", "case_03", "cooler_04")
        }
        loadBuildByProductIds(targetIds, presetName)
    }

    /** Tải một bộ cấu hình từ danh sách mã sản phẩm (dùng cho cả Preset và Cấu hình đã lưu). */
    fun loadBuildByProductIds(productIds: List<String>, buildLabel: String = "Cấu hình đã lưu") {
        val catalog = allProducts.associateBy { it.id }
        val loaded = productIds.mapNotNull { catalog[it] }.filter { it.inStock }
        selections = loaded.associateBy { it.categoryId }
        suggestionTrigger = selections[MAIN] ?: selections[CPU]
        recalculate()
        _events.trySend(BuildPcEvent.PresetApplied(buildLabel, selections.size))
    }

    /** Danh sách các linh kiện đang được chọn trong cấu hình hiện tại. */
    val selectedProductsList: List<Product>
        get() = _uiState.value.categories.mapNotNull { it.selectedProduct }

    /**
     * Bấm "Thêm vào giỏ":
     * - Cho phép bấm ngay khi đã chọn từ 1 linh kiện trở lên.
     * - Nếu chưa đủ 5 bộ phận thiết yếu và [forceIgnoreMissing] == false, hiện hộp thoại lưu ý
     *   để khách xác nhận (vì khách có thể đã có sẵn bộ phận đó ở nhà).
     */
    fun addBuildToCart(forceIgnoreMissing: Boolean = false) {
        val state = _uiState.value
        val products = state.categories.mapNotNull { it.selectedProduct }
        if (products.isEmpty()) return

        val missing = state.categories.filter { it.isRequired && !it.isSelected }
        if (!forceIgnoreMissing && missing.isNotEmpty()) {
            _events.trySend(
                BuildPcEvent.ConfirmMissingEssentials(
                    missingCategories = missing,
                    isDirectOrder = false
                )
            )
            return
        }
        CartRepository.addAll(products)
        _events.trySend(BuildPcEvent.AddedToCart(products.size, state.totalPrice))
    }

    /**
     * Bấm "Đặt hàng ngay" bên cạnh nút Thêm vào giỏ:
     * - Nếu chưa đủ 5 bộ phận thiết yếu và [forceIgnoreMissing] == false, hiện hộp thoại lưu ý xác nhận.
     * - Khi khách xác nhận (hoặc đã đủ 5 bộ phận thiết yếu), mở hộp thoại đặt hàng trực tiếp.
     */
    fun orderBuildDirectly(forceIgnoreMissing: Boolean = false) {
        val state = _uiState.value
        val products = state.categories.mapNotNull { it.selectedProduct }
        if (products.isEmpty()) return

        val missing = state.categories.filter { it.isRequired && !it.isSelected }
        if (!forceIgnoreMissing && missing.isNotEmpty()) {
            _events.trySend(
                BuildPcEvent.ConfirmMissingEssentials(
                    missingCategories = missing,
                    isDirectOrder = true
                )
            )
            return
        }
        _events.trySend(BuildPcEvent.OpenDirectCheckout(products, state.totalPrice))
    }

    // ---------------------------------------------------------------------------------------------
    // RULE 1 - Tự động tính toán (Auto-calculate)
    // ---------------------------------------------------------------------------------------------

    private fun recalculate() {
        val categories = categoryTemplates.map { it.copy(selectedProduct = selections[it.id]) }
        val selectedCount = categories.count { it.isSelected }
        val required = categories.filter { it.isRequired }
        val requiredSelected = required.count { it.isSelected }
        val isFullEssential = requiredSelected >= minOf(MIN_ESSENTIAL_COMPONENTS, required.size)

        val totalTdp = calculateTotalTdp(selections)
        val (suggestions, source) = buildSuggestions(categories)

        _uiState.value = BuildPcUiState(
            categories = categories,
            totalPrice = selections.values.sumOf { it.price },
            buildProgress = selectedCount,
            selectedCount = selectedCount,
            totalCount = categories.size,
            requiredSelectedCount = requiredSelected,
            requiredCount = required.size,
            totalTdp = totalTdp,
            recommendedPsuWattage = requiredPsuWattage(selections),
            suggestions = suggestions,
            suggestionSource = source,
            // Cho phép bấm Thêm vào giỏ / Đặt hàng ngay khi đã chọn ít nhất 1 linh kiện
            canAddToCart = selectedCount >= 1,
            isFullEssentialBuild = isFullEssential
        )
        CartRepository.updateActiveBuildProducts(selections.values.toList())
        saveState()
    }

    // ---------------------------------------------------------------------------------------------
    // RULE 2 - Lọc tương thích (Compatibility Filtering: Socket, RAM, PSU Wattage, Form Factor)
    // ---------------------------------------------------------------------------------------------

    fun getCompatibleProducts(
        categoryId: String,
        current: Map<String, Product> = selections
    ): List<Product> = allProducts
        .asSequence()
        .filter { it.categoryId == categoryId }
        .filter { isCompatible(it, current) }
        .sortedWith(compareByDescending<Product> { it.inStock }.thenBy { it.price })
        .toList()

    private fun isCompatible(candidate: Product, current: Map<String, Product>): Boolean {
        val others = current - candidate.categoryId
        val cpu = others[CPU]
        val main = others[MAIN]
        val ram = others[RAM]
        val cooler = others[COOLER]
        val psu = others[PSU]
        val pcCase = others[CASE]

        val matched = when (candidate.categoryId) {
            CPU -> (main == null || main.supportsSocket(candidate.socket)) &&
                (cooler == null || cooler.supportsSocket(candidate.socket))

            MAIN -> (cpu == null || candidate.supportsSocket(cpu.socket)) &&
                (ram == null || candidate.supportsRamType(ram.ramType)) &&
                (pcCase == null || pcCase.supportsFormFactor(candidate.formFactor))

            RAM -> main == null || candidate.supportsRamType(main.ramType)

            COOLER -> cpu == null || candidate.supportsSocket(cpu.socket)

            CASE -> main == null || candidate.supportsFormFactor(main.formFactor)

            PSU -> candidate.psuWattage >= requiredPsuWattage(others)

            else -> true
        }
        if (!matched) return false

        if (candidate.categoryId != PSU && psu != null && candidate.tdp > 0) {
            val newTotalTdp = calculateTotalTdp(others) + candidate.tdp
            if (newTotalTdp + PSU_HEADROOM_WATT > psu.psuWattage) return false
        }
        return true
    }

    private fun calculateTotalTdp(current: Map<String, Product>): Int =
        current.values.filter { it.categoryId != PSU }.sumOf { it.tdp }

    private fun requiredPsuWattage(current: Map<String, Product>): Int {
        val tdp = calculateTotalTdp(current)
        return if (tdp > 0) tdp + PSU_HEADROOM_WATT else 0
    }

    private fun resolveConflicts(
        current: Map<String, Product>,
        keepCategoryId: String
    ): Pair<Map<String, Product>, List<Product>> {
        var result = current
        val removed = mutableListOf<Product>()
        while (true) {
            val conflict = CONFLICT_CHECK_ORDER
                .asSequence()
                .filter { it != keepCategoryId }
                .mapNotNull { result[it] }
                .firstOrNull { !isCompatible(it, result) }
                ?: break
            result = result - conflict.categoryId
            removed += conflict
        }
        return result to removed
    }

    private fun getFilterHints(categoryId: String): List<FilterHint> {
        val others = selections - categoryId
        val hints = mutableListOf<FilterHint>()

        when (categoryId) {
            CPU -> others[MAIN]?.let { main ->
                main.socket?.let { hints += FilterHint.Socket(it, main) }
            }
            MAIN -> {
                others[CPU]?.let { cpu -> cpu.socket?.let { hints += FilterHint.Socket(it, cpu) } }
                others[RAM]?.let { ram -> ram.ramType?.let { hints += FilterHint.RamType(it, ram) } }
                others[CASE]?.let { c -> c.formFactor?.let { hints += FilterHint.FormFactor(it, c) } }
            }
            RAM -> others[MAIN]?.let { main ->
                main.ramType?.let { hints += FilterHint.RamType(it, main) }
            }
            COOLER -> others[CPU]?.let { cpu ->
                cpu.socket?.let { hints += FilterHint.Socket(it, cpu) }
            }
            CASE -> others[MAIN]?.let { main ->
                main.formFactor?.let { hints += FilterHint.FormFactor(it, main) }
            }
            PSU -> requiredPsuWattage(others).takeIf { it > 0 }?.let {
                hints += FilterHint.MinWattage(it)
            }
        }

        if (categoryId in POWER_HUNGRY_CATEGORIES) {
            others[PSU]?.let { psu ->
                val maxTdp = psu.psuWattage - PSU_HEADROOM_WATT - calculateTotalTdp(others)
                hints += FilterHint.MaxTdp(maxTdp.coerceAtLeast(0), psu)
            }
        }
        return hints
    }

    // ---------------------------------------------------------------------------------------------
    // RULE 3 - Gợi ý thông minh (Smart Auto-Suggestions)
    // ---------------------------------------------------------------------------------------------

    private fun buildSuggestions(
        categories: List<BuildCategory>
    ): Pair<List<Product>, SuggestionSource> {
        val trigger = suggestionTrigger?.takeIf { selections[it.categoryId]?.id == it.id }

        if (trigger != null) {
            val targetCategories = when (trigger.categoryId) {
                MAIN -> listOf(RAM, SSD, CPU)
                CPU -> listOf(MAIN, COOLER, RAM)
                VGA -> listOf(PSU, CPU, MAIN)
                RAM -> listOf(MAIN, CPU, SSD)
                else -> listOf(CPU, MAIN, RAM, SSD, PSU)
            }.filter { selections[it] == null }

            val list = targetCategories.flatMap { categoryId ->
                getCompatibleProducts(categoryId)
                    .filter { it.inStock }
                    .take(MAX_SUGGESTIONS_PER_CATEGORY)
            }
            if (list.isNotEmpty()) {
                val source = when (trigger.categoryId) {
                    MAIN -> SuggestionSource.FromMainboard(trigger)
                    CPU -> SuggestionSource.FromCpu(trigger)
                    else -> {
                        val nextCat = categories.firstOrNull { it.id == targetCategories.first() }
                        if (nextCat != null) SuggestionSource.NextMissing(nextCat) else SuggestionSource.Default
                    }
                }
                return list to source
            }
        }

        if (selections.isEmpty()) {
            return getCompatibleProducts(CPU).filter { it.inStock }.take(MAX_SUGGESTIONS) to
                SuggestionSource.Default
        }

        val next = categories.firstOrNull { it.isRequired && !it.isSelected }
            ?: categories.firstOrNull { !it.isSelected }
        if (next != null) {
            val list = getCompatibleProducts(next.id).filter { it.inStock }.take(MAX_SUGGESTIONS)
            if (list.isNotEmpty()) return list to SuggestionSource.NextMissing(next)
        }
        return emptyList<Product>() to SuggestionSource.Completed
    }

    private fun saveState() {
        savedStateHandle[KEY_SELECTED_IDS] = ArrayList(selections.values.map { it.id })
        savedStateHandle[KEY_TRIGGER_ID] = suggestionTrigger?.id
    }

    private fun restoreState() {
        val ids = savedStateHandle.get<ArrayList<String>>(KEY_SELECTED_IDS).orEmpty()
        selections = allProducts.filter { it.id in ids }.associateBy { it.categoryId }
        val triggerId = savedStateHandle.get<String>(KEY_TRIGGER_ID)
        suggestionTrigger = selections.values.find { it.id == triggerId }
    }
}
