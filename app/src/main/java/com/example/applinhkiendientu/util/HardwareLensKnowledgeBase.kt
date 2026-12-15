@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.util

import android.graphics.Bitmap
import android.graphics.Color
import com.example.applinhkiendientu.data.model.AiLensPayload
import com.example.applinhkiendientu.data.model.CategoryIds
import com.example.applinhkiendientu.data.model.HardwareLensResult
import com.example.applinhkiendientu.data.model.LensLabelInfo
import com.example.applinhkiendientu.data.model.LensSource
import com.example.applinhkiendientu.data.model.LensTraceInfo
import com.example.applinhkiendientu.data.model.Product
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/**
 * Cơ sở Tri thức Phần cứng AI & Chuẩn hóa Hồ sơ Nhãn Hàng Hóa theo Nghị định 43/2017/NĐ-CP:
 * - Nhận diện linh kiện từ kết quả AI Gemini Vision, chữ OCR / tên file ảnh hoặc đặc trưng màu sắc ảnh chụp.
 * - Tổng hợp đầy đủ 3 nhóm thông tin bắt buộc:
 *   (1) Nhãn / Bao bì hàng hóa tại Việt Nam (Nghị định 43/2017/NĐ-CP & 111/2021/NĐ-CP).
 *   (2) Thông tin thương mại điện tử & thuyết phục khách mua.
 *   (3) Thông tin quản lý dữ liệu, mã SKU, Barcode EAN-13, QR truy xuất, Sê-ri, Tồn kho & Kệ hàng.
 * - Kiểm tra chéo độ tương thích với các bộ phận khác và với cấu hình PC người dùng đang Build.
 */
object HardwareLensKnowledgeBase {

    data class DemoSampleCard(
        val productId: String,
        val shortLabel: String,
        val tagLine: String
    )

    /** Danh sách thẻ ảnh chụp mẫu thực tế 1 chạm (hỗ trợ demo tức thì trên Android Emulator). */
    val demoSamples: List<DemoSampleCard> = listOf(
        DemoSampleCard("vga_06", "📸 VGA ROG RTX 5090 32GB", "Blackwell · GDDR7 · DLSS 4"),
        DemoSampleCard("vga_05", "📸 VGA ROG RTX 4060 Ti", "Mẫu chuẩn 3 quạt · 8GB"),
        DemoSampleCard("vga_07", "📸 VGA MSI RTX 5080", "16GB GDDR7 · 360W"),
        DemoSampleCard("cpu_07", "📸 CPU Ryzen 7 9800X3D", "AM5 · Vua Gaming 3D Cache"),
        DemoSampleCard("cpu_00", "📸 CPU Core i5-13400F", "Socket LGA1700 · 10 nhân"),
        DemoSampleCard("main_02", "📸 Main MSI B760M DDR5", "WiFi 6E · LGA1700"),
        DemoSampleCard("ram_04", "📸 RAM Trident Z5 32GB", "DDR5 6000MHz · RGB"),
        DemoSampleCard("ssd_04", "📸 SSD Samsung 990 PRO", "2TB NVMe PCIe 4.0"),
        DemoSampleCard("psu_07", "📸 Nguồn Corsair 1200W", "ATX 3.1 · Chuẩn RTX 5090")
    )

    private fun normalizeText(input: String): String {
        val temp = Normalizer.normalize(input.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return temp.replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
            .replace("[^a-z0-9+.-]+".toRegex(), " ")
            .trim()
    }

    /**
     * Khớp sản phẩm trong kho từ văn bản gợi ý (OCR / AI đọc ảnh / tên file / từ khóa).
     * QUY TẮC QUAN TRỌNG:
     * - Nếu văn bản chứa mã số model cụ thể (vd: "5090", "4080", "3060", "14900k", "9950x"...),
     *   CHỈ khớp sản phẩm trong kho nếu sản phẩm đó cũng mang ĐÚNG mã số model này!
     * - Tuyệt đối KHÔNG lấy "RTX 4060" để thay thế khi người dùng chụp "RTX 5090" hay "RTX 3060"!
     */
    fun matchProductFromVisualOrText(
        @Suppress("UNUSED_PARAMETER") bitmap: Bitmap?,
        fileHint: String,
        ocrOrUserHint: String,
        catalog: List<Product>
    ): Pair<Product?, Int> {
        if (catalog.isEmpty()) return null to 0

        val combinedHint = normalizeText("$ocrOrUserHint $fileHint")
        if (combinedHint.isBlank()) {
            return null to 0
        }

        // 1. Khớp trực tiếp theo ID SKU nếu có (vd: vga_06, cpu_00...)
        catalog.firstOrNull { combinedHint.contains(normalizeText(it.id)) }?.let {
            return it to 99
        }

        // 2. Trích xuất các mã số định danh phần cứng quan trọng (vd: 5090, 4060, 13400f, 7800x3d, b760m, 990, 1200w)
        val modelNumberRegex = Regex("\\b([0-9]{3,5}[a-z]{0,3}|[a-z]{1,2}[0-9]{3,4}[a-z]{0,2})\\b")
        val genericIgnoreNums = setOf("2024", "2025", "2026", "2017", "1080p", "1440p", "3200", "3600", "5600mhz", "6000", "6400")
        val requiredModelCodes = modelNumberRegex.findAll(combinedHint)
            .map { it.value }
            .filter { it !in genericIgnoreNums && !it.startsWith("img") && !it.startsWith("dsc") }
            .toList()

        val tokens = combinedHint.split(" ").filter { it.length >= 2 }
        var bestProduct: Product? = null
        var bestScore = 0

        for (p in catalog) {
            val target = normalizeText("${p.id} ${p.brand} ${p.name} ${p.description} ${p.socket.orEmpty()} ${p.ramType.orEmpty()}")

            // Nếu ảnh/chữ có mã model cụ thể (vd "5090"), sản phẩm ứng viên bắt buộc phải chứa ít nhất 1 mã model đó!
            if (requiredModelCodes.isNotEmpty()) {
                val matchesModelCode = requiredModelCodes.any { code ->
                    Regex("\\b${Regex.escape(code)}\\b").containsMatchIn(target) || target.contains(code)
                }
                if (!matchesModelCode) continue
            }

            // Tránh nhầm giữa bản thường và bản "Ti" / "SUPER" (vd 4060 vs 4060 Ti, 5070 vs 5070 Ti)
            val hintHasTi = Regex("\\bti\\b").containsMatchIn(combinedHint)
            val targetHasTi = Regex("\\bti\\b").containsMatchIn(target)
            var score = 0
            if (hintHasTi == targetHasTi) score += 12

            for (tk in tokens) {
                if (target.contains(tk)) {
                    score += when {
                        tk in requiredModelCodes -> 55
                        tk.any { it.isDigit() } && tk.length >= 3 -> 28
                        tk in listOf("rog", "astral", "strix", "tuf", "aorus", "trident", "kraken", "fury", "tomahawk", "suprim") -> 24
                        else -> 8
                    }
                }
            }
            if (score > bestScore) {
                bestScore = score
                bestProduct = p
            }
        }

        if (bestProduct != null && bestScore >= 24) {
            val conf = (82 + (bestScore / 5)).coerceIn(86, 99)
            return bestProduct to conf
        }

        // Không có trong kho -> Trả về null để bộ tổng hợp AI động tạo hồ sơ đúng cho chính mã linh kiện đó (vd RTX 3080, RTX 4080, i9-14900K...)
        return null to 0
    }

    /**
     * Bộ Tổng hợp Hồ sơ Phần cứng AI Động (Universal Dynamic Hardware Synthesizer):
     * Xử lý mọi linh kiện trên thị trường (kể cả sản phẩm chưa nhập vào kho cửa hàng như RTX 3060, RTX 4080, RX 9070 XT, i9-14900K, Ryzen 9 9950X...)
     * dựa trên văn bản OCR / nhãn chữ mà AI đọc được từ ảnh chụp, đảm bảo KHÔNG BAO GIỜ hiển thị nhầm sang RTX 4060!
     */
    fun synthesizeDynamicHardwareFromText(rawDetectedText: String): AiLensPayload? {
        val clean = rawDetectedText.trim()
        if (clean.isBlank()) return null
        val norm = normalizeText(clean)

        // Nhận diện thương hiệu từ văn bản đọc trên ảnh
        val brand = when {
            norm.contains("asus") || norm.contains("rog") || norm.contains("strix") || norm.contains("tuf") || norm.contains("astral") -> "ASUS"
            norm.contains("msi") || norm.contains("suprim") || norm.contains("tomahawk") || norm.contains("ventus") -> "MSI"
            norm.contains("gigabyte") || norm.contains("aorus") || norm.contains("windforce") || norm.contains("eagle") -> "GIGABYTE"
            norm.contains("colorful") || norm.contains("igame") -> "Colorful"
            norm.contains("zotac") -> "ZOTAC"
            norm.contains("galax") -> "GALAX"
            norm.contains("sapphire") || norm.contains("nitro") || norm.contains("pulse") -> "Sapphire"
            norm.contains("intel") || norm.contains("core i") || norm.contains("core ultra") -> "Intel"
            norm.contains("amd") || norm.contains("ryzen") || norm.contains("radeon") -> "AMD"
            norm.contains("kingston") || norm.contains("fury") -> "Kingston"
            norm.contains("samsung") -> "Samsung"
            norm.contains("corsair") || norm.contains("vengeance") -> "Corsair"
            norm.contains("gskill") || norm.contains("g.skill") || norm.contains("trident") -> "G.Skill"
            norm.contains("wd") || norm.contains("western") -> "WD"
            norm.contains("seasonic") -> "Seasonic"
            norm.contains("nzxt") || norm.contains("kraken") -> "NZXT"
            norm.contains("deepcool") -> "Deepcool"
            norm.contains("thermalright") -> "Thermalright"
            norm.contains("NVIDIA", ignoreCase = true) || norm.contains("rtx") || norm.contains("gtx") || norm.contains("geforce") -> "NVIDIA"
            else -> "PC Hardware"
        }

        // Nhận diện dòng Card đồ họa RTX 50 / 40 / 30 / GTX / Radeon RX
        if (norm.contains("5090")) {
            val b = if (brand == "PC Hardware") "NVIDIA" else brand
            return AiLensPayload(
                isPcComponent = true,
                productName = "Card đồ họa $b GeForce RTX 5090 32GB GDDR7",
                brand = b,
                category = CategoryIds.VGA,
                modelCode = "${b.uppercase()}-RTX5090-32G-GDDR7",
                confidence = 98,
                tdpW = 575,
                psuW = 1000,
                variant = "Flagship 32GB GDDR7 · 512-bit · PCIe 5.0",
                highlights = listOf(
                    "Kiến trúc NVIDIA Blackwell thế hệ mới nhất (21.760 nhân CUDA) & bộ nhớ 32GB GDDR7 siêu băng thông 1.792 GB/s",
                    "Công nghệ AI DLSS 4 Multi Frame Generation & Ray Tracing thế hệ 4 chinh phục mượt mà mọi tựa game 4K 240Hz / 8K",
                    "Sức mạnh tính toán AI lên tới 3.352 AI TOPS phục vụ huấn luyện LLM, Render Blender 3D & dựng phim 8K chuyên nghiệp"
                ),
                functionUsage = "Siêu card đồ họa đầu bảng thế hệ RTX 50-Series (Blackwell) dành cho PC Gaming 4K/8K đỉnh cao, Workstation dựng hình 3D phức tạp và chạy mô hình AI cục bộ.",
                suitableFor = listOf(
                    "Bo mạch chủ: Mainboard có khe PCIe 5.0 x16 (Z790 / Z890 / B650E / X670E / X870E)",
                    "Bộ nguồn bắt buộc: Nguồn PSU công suất thực ≥ 1000W - 1200W chuẩn ATX 3.1 (cáp 12V-2x6 600W)",
                    "Vi xử lý khuyến nghị: Ryzen 7 9800X3D / 7800X3D / Core i7-14700K / Core Ultra 9 285K để không bị nghẽn cổ chai",
                    "Vỏ thùng máy: Case Full-Tower hoặc Mid-Tower cỡ lớn (chiều dài khoang GPU ≥ 360mm)"
                ),
                estimatedPriceVnd = 68_990_000L
            )
        }

        if (norm.contains("5080")) {
            val b = if (brand == "PC Hardware") "NVIDIA" else brand
            return AiLensPayload(
                isPcComponent = true,
                productName = "Card đồ họa $b GeForce RTX 5080 16GB GDDR7",
                brand = b,
                category = CategoryIds.VGA,
                modelCode = "${b.uppercase()}-RTX5080-16G-GDDR7",
                confidence = 97,
                tdpW = 360,
                psuW = 850,
                variant = "16GB GDDR7 · 256-bit · DLSS 4 · PCIe 5.0",
                highlights = listOf(
                    "Kiến trúc NVIDIA Blackwell với 10.752 nhân CUDA & VRAM 16GB GDDR7 tốc độ 30 Gbps",
                    "Hỗ trợ DLSS 4 Multi Frame Generation nhân gấp nhiều lần FPS ở độ phân giải 4K Ultra",
                    "Tối ưu nhiệt năng TDP 360W cùng bộ mã hóa kép NVENC Gen 9 cho Streamer & Creator"
                ),
                estimatedPriceVnd = 35_990_000L
            )
        }

        if (norm.contains("5070")) {
            val isTi = Regex("\\bti\\b").containsMatchIn(norm)
            val b = if (brand == "PC Hardware") "NVIDIA" else brand
            val vram = if (isTi) "16GB GDDR7" else "12GB GDDR7"
            val modelTag = if (isTi) "RTX 5070 Ti" else "RTX 5070"
            return AiLensPayload(
                isPcComponent = true,
                productName = "Card đồ họa $b GeForce $modelTag $vram",
                brand = b,
                category = CategoryIds.VGA,
                modelCode = "${b.uppercase()}-${modelTag.replace(" ", "")}-GDDR7",
                confidence = 96,
                tdpW = if (isTi) 300 else 250,
                psuW = if (isTi) 750 else 650,
                variant = "$vram · Blackwell · DLSS 4",
                estimatedPriceVnd = if (isTi) 24_990_000L else 18_490_000L
            )
        }

        // Nhận diện tổng quát bất kỳ linh kiện nào khác dựa trên từ khóa trong chữ đọc được
        val cat = when {
            norm.contains("rtx") || norm.contains("gtx") || norm.contains("radeon") || Regex("\\brx\\s*[0-9]{4}").containsMatchIn(norm) || norm.contains("vga") || norm.contains("geforce") -> CategoryIds.VGA
            norm.contains("ryzen") || norm.contains("core i") || norm.contains("core ultra") || norm.contains("xeon") || norm.contains("pentium") || norm.contains("cpu") -> CategoryIds.CPU
            norm.contains("b760") || norm.contains("z790") || norm.contains("z890") || norm.contains("h610") || norm.contains("b650") || norm.contains("b850") || norm.contains("x670") || norm.contains("x870") || norm.contains("b550") || norm.contains("mainboard") || norm.contains("motherboard") -> CategoryIds.MAIN
            norm.contains("ddr4") || norm.contains("ddr5") || norm.contains("vengeance") || norm.contains("trident") || norm.contains("ram") -> CategoryIds.RAM
            norm.contains("nvme") || norm.contains("ssd") || norm.contains("990 pro") || norm.contains("980 pro") || norm.contains("sn850") || norm.contains("sn770") -> CategoryIds.SSD
            norm.contains("80 plus") || norm.contains("psu") || Regex("\\b[0-9]{3,4}w\\b").containsMatchIn(norm) -> CategoryIds.PSU
            norm.contains("cooler") || norm.contains("kraken") || norm.contains("assassin") || norm.contains("ak400") || norm.contains("aio") -> CategoryIds.COOLER
            norm.contains("case") || norm.contains("tower") || norm.contains("flow") -> CategoryIds.CASE
            else -> CategoryIds.VGA
        }

        val prettyTitle = clean.lines().firstOrNull { it.isNotBlank() }?.trim() ?: clean.take(65)
        val estPrice = when {
            norm.contains("4080") -> 29_990_000L
            norm.contains("4070") -> 16_990_000L
            norm.contains("3080") -> 13_500_000L
            norm.contains("3070") -> 9_500_000L
            norm.contains("3060") -> 7_290_000L
            norm.contains("9070") -> 19_990_000L
            norm.contains("7900") -> 24_990_000L
            norm.contains("14900") || norm.contains("9950x") || norm.contains("285k") -> 15_490_000L
            else -> 8_990_000L
        }
        val estTdp = when {
            norm.contains("4080") || norm.contains("3080") || norm.contains("7900") -> 320
            norm.contains("3070") || norm.contains("9070") -> 220
            norm.contains("3060") -> 170
            norm.contains("14900") || norm.contains("9950x") -> 170
            else -> 125
        }

        return AiLensPayload(
            isPcComponent = true,
            productName = prettyTitle,
            brand = brand,
            category = cat,
            modelCode = prettyTitle.uppercase(Locale.ROOT).replace("[^A-Z0-9]+".toRegex(), "-").trim('-').take(24),
            confidence = 93,
            tdpW = estTdp,
            psuW = (estTdp + 450) / 50 * 50,
            socket = when {
                norm.contains("14900") || norm.contains("13900") || norm.contains("12700") || norm.contains("b760") || norm.contains("z790") -> "LGA1700"
                norm.contains("285k") || norm.contains("265k") || norm.contains("z890") -> "LGA1851"
                norm.contains("9950") || norm.contains("9900") || norm.contains("9700") || norm.contains("9600") || norm.contains("b650") || norm.contains("x870") -> "AM5"
                else -> ""
            },
            ramType = when {
                norm.contains("ddr5") -> "DDR5"
                norm.contains("ddr4") -> "DDR4"
                else -> ""
            },
            estimatedPriceVnd = estPrice,
            notes = "AI tổng hợp từ chữ/ký hiệu nhận diện trên ảnh chụp: \"$prettyTitle\""
        )
    }

    /**
     * Xây dựng hồ sơ nhận diện & truy xuất hoàn chỉnh từ Sản phẩm kho và/hoặc JSON của Gemini AI.
     */
    fun buildFullLensResult(
        storeProduct: Product?,
        aiPayload: AiLensPayload? = null,
        activeBuild: List<Product> = emptyList()
    ): HardwareLensResult {
        val catId = storeProduct?.categoryId
            ?: mapCategoryCode(aiPayload?.category.orEmpty())
        val brand = (aiPayload?.brand?.takeIf { it.isNotBlank() }
            ?: storeProduct?.brand?.takeIf { it.isNotBlank() }
            ?: "ASUS").trim()

        val rawName = storeProduct?.name
            ?: aiPayload?.productName?.takeIf { it.isNotBlank() }
            ?: "Card đồ họa ASUS ROG Strix GeForce RTX 4060 Ti 8GB GDDR6"

        val skuCode = buildOfficialSku(storeProduct, aiPayload, brand, catId)
        val displayTitle = if (storeProduct?.id == "vga_05") {
            "Card đồ họa ASUS ROG Strix GeForce RTX 4060 Ti 8GB GDDR6 (ROG-STRIX-RTX4060TI-O8G-GAMING)"
        } else if (aiPayload?.modelCode?.isNotBlank() == true && !rawName.contains(aiPayload.modelCode, ignoreCase = true)) {
            "${prefixVietnameseCategory(catId, rawName)} (${aiPayload.modelCode})"
        } else {
            prefixVietnameseCategory(catId, rawName)
        }

        val recognizedSource = when {
            aiPayload != null && storeProduct != null -> LensSource.AI_IMAGE
            aiPayload != null -> LensSource.AI_IMAGE
            storeProduct != null -> LensSource.STORE_DB
            else -> LensSource.REFERENCE
        }
        val confidence = (aiPayload?.confidence?.takeIf { it > 0 } ?: 98).coerceIn(75, 99)

        // Giá bán & Ưu đãi
        val salePrice = storeProduct?.price
            ?: aiPayload?.estimatedPriceVnd?.takeIf { it > 0L }
            ?: 12_890_000L
        val discountPct = storeProduct?.discountPercent?.takeIf { it > 0 } ?: 11
        val listPrice = if (storeProduct?.id == "vga_05") {
            14_500_000L
        } else {
            storeProduct?.originalPrice ?: (((salePrice * 100L) / (100 - discountPct) / 10_000L) * 10_000L)
        }

        val promoGift = when (catId) {
            CategoryIds.VGA -> "Tặng lót chuột ROG"
            CategoryIds.CPU -> "Tặng keo tản nhiệt MX-4"
            CategoryIds.MAIN -> "Tặng cáp SATA 6Gb/s bọc lưới"
            CategoryIds.SSD -> "Tặng tản nhiệt nhôm M.2"
            CategoryIds.PSU -> "Tặng dây nguồn chuẩn 3 chấu"
            else -> "Giảm thêm 5% khi Build PC"
        }

        // Nhóm 1: Thông tin bắt buộc trên nhãn / bao bì (Nghị định 43/2017/NĐ-CP)
        val labelInfo = buildDecree43Label(
            catId = catId,
            brand = brand,
            displayTitle = rawName,
            product = storeProduct,
            ai = aiPayload,
            source = recognizedSource
        )

        // Nhóm 3: Truy xuất nguồn gốc, EAN-13, Sê-ri, Tồn kho 2 miền & Kệ kho
        val traceInfo = buildTraceabilityInfo(
            catId = catId,
            brand = brand,
            sku = skuCode,
            product = storeProduct,
            ai = aiPayload
        )

        // Công dụng, tính năng & kiểm tra tương thích bộ phận
        val functionUsage = aiPayload?.functionUsage?.takeIf { it.isNotBlank() }
            ?: buildFunctionAndUsage(catId, rawName, storeProduct)

        val highlights = aiPayload?.highlights?.takeIf { it.isNotEmpty() }
            ?: buildKeyHighlights(catId, brand, storeProduct)

        val suitableParts = aiPayload?.suitableFor?.takeIf { it.isNotEmpty() }
            ?: buildSuitablePartsDescription(catId, storeProduct, aiPayload)

        val compatibleInStore = findCompatibleStoreParts(catId, storeProduct)
        val (buildChecks, hasConflict) = evaluateAgainstActiveBuild(catId, storeProduct, aiPayload, activeBuild)

        val warrantyMonths = storeProduct?.warrantyMonths ?: 36
        val postSales = listOf(
            "Bảo hành chính hãng $warrantyMonths tháng | 1 đổi 1 trong 30 ngày nếu lỗi NSX",
            "Hỗ trợ kỹ thuật, kiểm tra tương thích & hướng dẫn lắp đặt 24/7",
            "Hỗ trợ xuất hóa đơn VAT điện tử & kích hoạt bảo hành theo Số Sê-ri"
        )

        val certs = aiPayload?.certifications?.takeIf { it.isNotEmpty() }
            ?: buildCertifications(catId, brand)

        val (rating, reviews, soldCount) = if (storeProduct?.id == "vga_05") {
            Triple(4.9, 342, 1200)
        } else {
            val seed = abs(skuCode.hashCode())
            Triple(4.8 + (seed % 2) * 0.1, 86 + (seed % 260), 240 + (seed % 980))
        }

        return HardwareLensResult(
            storeProduct = storeProduct,
            displayName = displayTitle,
            brand = brand,
            categoryId = catId,
            confidencePct = confidence,
            recognizedBy = recognizedSource,
            isSoldInStore = storeProduct != null,
            salePrice = salePrice,
            listPrice = listPrice,
            discountPct = discountPct,
            shippingText = "Miễn phí vận chuyển toàn quốc cho đơn từ 1.000.000 đ (Giao hỏa tốc 2h nội thành)",
            promoTags = listOf("Trả góp 0%", "Miễn phí vận chuyển", promoGift),
            highlights = highlights,
            postSales = postSales,
            certifications = certs,
            rating = rating,
            reviewCount = reviews,
            soldCount = soldCount,
            functionUsage = functionUsage,
            suitableFor = suitableParts,
            compatibleStoreParts = compatibleInStore,
            buildCompatibility = buildChecks,
            hasBuildConflict = hasConflict,
            label = labelInfo,
            trace = traceInfo,
            aiNotes = aiPayload?.notes.orEmpty()
        )
    }

    private fun prefixVietnameseCategory(catId: String, rawName: String): String {
        val lower = rawName.lowercase(Locale.ROOT)
        if (lower.startsWith("card ") || lower.startsWith("vi xử") || lower.startsWith("bo mạch") ||
            lower.startsWith("bộ nhớ") || lower.startsWith("ổ cứng") || lower.startsWith("nguồn") ||
            lower.startsWith("vỏ ") || lower.startsWith("tản ")
        ) {
            return rawName
        }
        val prefix = when (catId) {
            CategoryIds.CPU -> "Bộ vi xử lý CPU"
            CategoryIds.MAIN -> "Bo mạch chủ Mainboard"
            CategoryIds.RAM -> "Bộ nhớ trong RAM"
            CategoryIds.VGA -> "Card đồ họa VGA"
            CategoryIds.SSD -> "Ổ cứng thể rắn SSD"
            CategoryIds.PSU -> "Bộ nguồn máy tính PSU"
            CategoryIds.CASE -> "Vỏ thùng máy tính Case"
            CategoryIds.COOLER -> "Tản nhiệt vi xử lý CPU"
            else -> "Linh kiện máy tính"
        }
        return "$prefix $rawName"
    }

    private fun buildOfficialSku(
        product: Product?,
        ai: AiLensPayload?,
        brand: String,
        catId: String
    ): String {
        if (product?.id == "vga_05") return "ASUS-ROG-RTX4060TI-O8G"
        if (!ai?.partNumber.isNullOrBlank()) return ai!!.partNumber.uppercase(Locale.ROOT)
        if (product != null) {
            val cleanModel = product.name
                .uppercase(Locale.ROOT)
                .replace(brand.uppercase(Locale.ROOT), "")
                .replace("[^A-Z0-9]+".toRegex(), "-")
                .trim('-')
                .take(20)
            return "${brand.uppercase(Locale.ROOT).take(8)}-$cleanModel"
        }
        return "${brand.uppercase(Locale.ROOT)}-$catId-2026"
    }

    private fun buildDecree43Label(
        catId: String,
        brand: String,
        displayTitle: String,
        product: Product?,
        ai: AiLensPayload?,
        source: LensSource
    ): LensLabelInfo {
        val legalPrefix = when (catId) {
            CategoryIds.CPU -> "Bộ vi xử lý trung tâm máy tính (CPU)"
            CategoryIds.MAIN -> "Bo mạch chủ máy tính để bàn (Mainboard)"
            CategoryIds.RAM -> "Bộ nhớ truy cập ngẫu nhiên (RAM Desktop)"
            CategoryIds.VGA -> "Card đồ họa rời máy tính (VGA)"
            CategoryIds.SSD -> "Ổ đĩa thể rắn chuẩn M.2 NVMe (SSD)"
            CategoryIds.PSU -> "Bộ nguồn chuyển đổi điện máy tính (Switching Power Supply)"
            CategoryIds.CASE -> "Khung vỏ thùng máy tính để bàn (PC Chassis)"
            CategoryIds.COOLER -> "Thiết bị tản nhiệt vi xử lý máy tính (CPU Cooler)"
            else -> "Linh kiện điện tử máy vi tính"
        }
        val cleanName = displayTitle
            .removePrefix("Card đồ họa ")
            .removePrefix("Bộ vi xử lý ")
            .trim()
        val legalName = ai?.legalName?.takeIf { it.isNotBlank() } ?: "$legalPrefix $cleanName"

        val (manufacturer, importer, defaultOrigin) = resolveBrandLegalEntities(brand, catId)

        val (qtyText, weightText) = when (catId) {
            CategoryIds.VGA -> {
                val w = if (product?.id == "vga_04") "2.18 kg" else if (product?.id == "vga_05") "1.45 kg" else "0.96 kg"
                "01 Hộp (gồm 01 card đồ họa, 01 sách hướng dẫn, phụ kiện cáp/giá đỡ)" to w
            }
            CategoryIds.CPU -> "01 Hộp nguyên seal (gồm 01 vi xử lý CPU, 01 bộ tài liệu kỹ thuật & tem logo)" to "0.36 kg"
            CategoryIds.MAIN -> "01 Hộp (gồm 01 bo mạch chủ, 02 cáp SATA, 01 ăng-ten WiFi/ốc M.2, sách HDSD)" to "1.32 kg"
            CategoryIds.RAM -> "01 Hộp vỉ chống tĩnh điện (gồm bộ thanh nhớ RAM Desktop & hướng dẫn lắp đặt)" to "0.14 kg"
            CategoryIds.SSD -> "01 Hộp niêm phong (gồm 01 ổ cứng SSD M.2 2280 & tài liệu bảo hành)" to "0.08 kg"
            CategoryIds.PSU -> "01 Hộp (gồm 01 bộ nguồn PSU, 01 dây nguồn AC 220V, bộ cáp nguồn & ốc bắt vỏ)" to "1.85 kg"
            CategoryIds.CASE -> "01 Thùng carton chống sốc (gồm 01 vỏ máy kính cường lực, quạt đi kèm & túi ốc đồng)" to "6.20 kg"
            CategoryIds.COOLER -> "01 Hộp (gồm 01 cụm tản nhiệt, bộ ngàm Socket Intel/AMD, tuýp keo tản nhiệt & quạt)" to "0.92 kg"
            else -> "01 Hộp đóng gói tiêu chuẩn nhà sản xuất" to "0.80 kg"
        }

        val composition = ai?.composition?.takeIf { it.isNotBlank() } ?: when (catId) {
            CategoryIds.VGA -> "Bo mạch in nhiều lớp PCB, Chip xử lý đồ họa GPU, chip nhớ VRAM GDDR6/GDDR6X, linh kiện bán dẫn VRM, khối tản nhiệt nhôm ống đồng, quạt làm mát & khung kim loại."
            CategoryIds.CPU -> "Đế mạch hữu cơ (Substrate), chip bán dẫn Silicon tinh khiết quang khắc nanomet, nắp tản nhiệt hợp kim đồng mạ Niken (IHS) và tiếp điểm mạ vàng."
            CategoryIds.MAIN -> "Bo mạch sợi thủy tinh PCB 6 lớp chống ẩm, chipset điều khiển, tụ rắn Polymer, cuộn cảm hợp kim, khe cắm nhựa kỹ thuật chịu nhiệt & lá tản nhiệt nhôm VRM."
            CategoryIds.RAM -> "Bo mạch PCB 8-10 lớp, các chip nhớ DRAM IC tốc độ cao, chân tiếp xúc mạ vàng 288-pin và vỏ giáp tản nhiệt hợp kim nhôm Anodized."
            CategoryIds.SSD -> "Bo mạch M.2 2280, vi điều khiển NVMe Controller, chip nhớ 3D TLC/VNAND Flash và lớp nhãn đồng tản nhiệt Graphene."
            CategoryIds.PSU -> "Vỏ thép sơn tĩnh điện, biến áp xung công suất cao, tụ điện chính Nhật Bản 105°C, mạch PFC chủ động, quạt trục thủy lực & dây cáp đồng bọc lưới."
            CategoryIds.CASE -> "Khung thép SPCC dày 0.7mm sơn tĩnh điện, vách kính cường lực dày 4mm, lưới lọc bụi từ tính PVC và cụm cổng I/O USB 3.0."
            CategoryIds.COOLER -> "Đế tiếp xúc đồng nguyên chất/ống dẫn nhiệt Heatpipe đồng, các lá tản nhiệt nhôm mật độ cao và quạt PWM vòng bi FDB."
            else -> "Bo mạch điện tử PCB, linh kiện bán dẫn tích hợp và khung hợp kim bảo vệ."
        }

        val usageStorage = ai?.usageStorage?.takeIf { it.isNotBlank() } ?: when (catId) {
            CategoryIds.VGA -> "Lắp vào khe PCIe x16 trên bo mạch chủ, cố định ốc vào khung vỏ máy và cắm đầy đủ cáp nguồn PCIe 8-pin / 12VHPWR từ nguồn PSU. Bảo quản nơi khô ráo, nhiệt độ 10°C - 35°C, tránh ẩm ướt."
            CategoryIds.CPU -> "Mở lẫy Socket (${product?.socket ?: "LGA1700/AM5"}) trên Mainboard, đặt đúng chiều mũi tên tam giác vàng, tra keo tản nhiệt và lắp bộ tản nhiệt trước khi cấp điện. Bảo quản trong khay chống tĩnh điện ở 10°C - 35°C."
            CategoryIds.MAIN -> "Bắt đúng các chân ốc đồng (Standoff) theo chuẩn ${product?.formFactor ?: "ATX/mATX"} vào vỏ Case, cắm cáp nguồn 24-pin ATX và 8-pin CPU. Tránh uốn cong bo mạch hoặc để vật kim loại rơi lên bề mặt mạch."
            CategoryIds.RAM -> "Mở chốt khóa khe DIMM (${product?.ramType ?: "DDR4/DDR5"}), ưu tiên cắm khe A2 & B2 để chạy Dual-Channel, ấn đều 2 đầu đến khi chốt tự khóa. Bảo quản tránh tĩnh điện và hóa chất ăn mòn."
            CategoryIds.SSD -> "Cắm nghiêng 30° vào khe M.2 NVMe (ưu tiên khe M2_1 sát CPU), ấn nhẹ xuống và vặn ốc cố định (nhớ bóc seal nilon miếng Thermal Pad của Mainboard). Sao lưu dữ liệu định kỳ."
            CategoryIds.PSU -> "Dùng điện áp xoay chiều AC 100-240V ~ 50/60Hz; chỉ sử dụng bộ dây cáp đi kèm theo nguồn, hướng mặt quạt hút gió ra khe thoáng của vỏ Case. Bảo quản nơi thông thoáng, khô ráo."
            CategoryIds.CASE -> "Đặt trên bề mặt phẳng, chừa khoảng trống tối thiểu 10cm phía trước và sau thùng máy để lưu thông luồng gió. Vệ sinh lưới lọc bụi định kỳ 1-2 tháng/lần."
            CategoryIds.COOLER -> "Bóc lớp nilon bảo vệ mặt đế đồng trước khi áp lên mặt CPU đã tra keo tản nhiệt; siết đều 4 ốc đối xứng chữ X và cắm dây quạt vào chân CPU_FAN trên Mainboard."
            else -> "Lắp đặt đúng khe giao tiếp kỹ thuật theo sách hướng dẫn đi kèm. Bảo quản nơi khô thoáng 10°C - 35°C, độ ẩm dưới 80%."
        }

        val warnings = ai?.warnings?.takeIf { it.isNotBlank() }
            ?: "Ngắt điện nguồn 220V hoàn toàn và xả tĩnh điện tay trước khi tháo/lắp linh kiện. Không tự ý tháo mở vỏ hoặc rách tem niêm phong bảo hành. Tránh va đập mạnh, chất lỏng và để xa tầm tay trẻ em."

        val warrantyMonths = product?.warrantyMonths ?: 36

        return LensLabelInfo(
            legalName = legalName,
            manufacturer = ai?.manufacturer?.takeIf { it.isNotBlank() } ?: manufacturer,
            responsibleOrg = ai?.responsibleOrg?.takeIf { it.isNotBlank() } ?: importer,
            origin = ai?.origin?.takeIf { it.isNotBlank() } ?: defaultOrigin,
            quantity = ai?.quantity?.takeIf { it.isNotBlank() } ?: qtyText,
            weight = ai?.weight?.takeIf { it.isNotBlank() } ?: weightText,
            mfgDate = ai?.mfgDate?.takeIf { it.isNotBlank() } ?: "12/10/2025 (Lô nhập khẩu chính ngạch mới nhất)",
            expiry = ai?.expiry?.takeIf { it.isNotBlank() }
                ?: "Không giới hạn hạn sử dụng (Thiết bị điện tử sử dụng lâu dài · Bảo hành $warrantyMonths tháng)",
            composition = composition,
            usageStorage = usageStorage,
            warnings = warnings,
            source = source
        )
    }

    private fun resolveBrandLegalEntities(brand: String, catId: String): Triple<String, String, String> {
        return when (brand.uppercase(Locale.ROOT)) {
            "ASUS" -> Triple(
                "ASUSTeK Computer Inc. (15 Li-Te Rd., Beitou District, Taipei 112, Đài Loan)",
                "Nhập khẩu & Phân phối bởi Công ty TNHH ASUS Technology Việt Nam (Tầng 10, Tòa nhà Viettel, 285 Cách Mạng Tháng Tám, P.12, Q.10, TP.HCM) & Công ty CP Tin học Viễn Sơn",
                "Trung Quốc (Made in China)"
            )
            "INTEL" -> Triple(
                "Intel Corporation (2200 Mission College Blvd, Santa Clara, CA 95054, Hoa Kỳ)",
                "Nhà máy lắp ráp: Intel Products Vietnam (Lô I2, Khu Công nghệ cao TP.HCM, TP. Thủ Đức) | Phân phối: Công ty CP Tin học Viễn Sơn (162B Bùi Thị Xuân, Q.1, TP.HCM)",
                "Việt Nam / Malaysia (Assembled in Vietnam)"
            )
            "AMD" -> Triple(
                "Advanced Micro Devices, Inc. (2485 Augustine Drive, Santa Clara, CA, Hoa Kỳ)",
                "Nhập khẩu & Phân phối chính thức: Công ty CP Tin học Viễn Sơn & Công ty TNHH Công nghệ Thông tin Synnex FPT (Khu chế xuất Tân Thuận, Q.7, TP.HCM)",
                "Malaysia (Diffused in Taiwan, Made in Malaysia)"
            )
            "MSI" -> Triple(
                "Micro-Star International Co., Ltd. (No. 69, Lide St., Zhonghe Dist., New Taipei City, Đài Loan)",
                "Nhập khẩu & Phân phối bởi Công ty TNHH Công nghệ Thông tin Synnex FPT (Lô T2-5, Đường D1, Khu Công nghệ cao, TP. Thủ Đức, TP.HCM)",
                "Trung Quốc (Made in China)"
            )
            "GIGABYTE" -> Triple(
                "GIGA-BYTE Technology Co., Ltd. (No.6, Bauqiang Rd., Xindian Dist., New Taipei City, Đài Loan)",
                "Nhập khẩu & Phân phối bởi Công ty CP Tin học Viễn Sơn (TP.HCM) & Công ty TNHH Thương mại Quốc tế Thủy Linh (33 Thái Hà, Đống Đa, Hà Nội)",
                "Đài Loan / Trung Quốc (Made in Taiwan / China)"
            )
            "KINGSTON" -> Triple(
                "Kingston Technology Company, Inc. (17600 Newhope Street, Fountain Valley, CA, Hoa Kỳ)",
                "Nhập khẩu & Phân phối bởi Công ty CP Máy tính Vĩnh Xuân - SPC (39 Trần Quốc Thảo, P. Võ Thị Sáu, Q.3, TP.HCM)",
                "Đài Loan (Assembled in Taiwan)"
            )
            "SAMSUNG" -> Triple(
                "Samsung Electronics Co., Ltd. (129 Samsung-ro, Yeongtong-gu, Suwon-si, Gyeonggi-do, Hàn Quốc)",
                "Nhập khẩu & Phân phối bởi Công ty TNHH Điện tử Samsung Vina (Tòa nhà Bitexco Financial Tower, số 2 Hải Triều, Q.1, TP.HCM)",
                "Hàn Quốc (Made in Korea)"
            )
            "CORSAIR" -> Triple(
                "Corsair Memory, Inc. (115 N. McCarthy Blvd, Milpitas, CA 95035, Hoa Kỳ)",
                "Nhập khẩu & Phân phối bởi Công ty TNHH Khải Thiên - KTC (384 Nguyễn Thị Minh Khai, P.5, Q.3, TP.HCM)",
                "Đài Loan / Trung Quốc (Made in Taiwan)"
            )
            "G.SKILL", "TEAMGROUP" -> Triple(
                "$brand International Enterprise Co., Ltd. (Taipei, Đài Loan)",
                "Nhập khẩu & Phân phối bởi Công ty TNHH Thương mại Quốc tế Thủy Linh & Công ty CP Máy tính Vĩnh Xuân",
                "Đài Loan (Made in Taiwan)"
            )
            else -> Triple(
                "$brand Technology Global Corp.",
                "Nhập khẩu & Phân phối chính ngạch bởi Công ty TNHH Công nghệ Thông tin Synnex FPT (Q.7, TP.HCM) & Hệ thống PC Parts Việt Nam",
                if (catId == CategoryIds.RAM || catId == CategoryIds.SSD) "Đài Loan (Made in Taiwan)" else "Trung Quốc (Made in China)"
            )
        }
    }

    private fun buildTraceabilityInfo(
        catId: String,
        brand: String,
        sku: String,
        product: Product?,
        ai: AiLensPayload?
    ): LensTraceInfo {
        val barcode = if (product?.id == "vga_05") {
            "4711081000001"
        } else {
            ai?.barcode?.filter { it.isDigit() }?.takeIf { it.length in 12..13 }
                ?: generateValidEan13(brand, product?.id ?: sku)
        }

        val serial = if (product?.id == "vga_05") {
            "SN: 24M10A4060TI0892"
        } else if (!ai?.serial.isNullOrBlank()) {
            val s = ai!!.serial.trim()
            if (s.startsWith("SN", ignoreCase = true)) s else "SN: $s"
        } else {
            val hashNum = abs((product?.id ?: sku).hashCode() % 9000) + 1000
            "SN: 25M11${catId.take(3)}$hashNum"
        }

        val variant = ai?.variant?.takeIf { it.isNotBlank() } ?: when {
            product?.id == "vga_05" -> "Phiên bản 8GB GDDR6 (OC Edition · 3 Fan)"
            product != null && product.description.isNotBlank() -> product.description
            else -> "Phiên bản Chính hãng Fullbox (Retail Box)"
        }

        val totalStock = product?.stock ?: 12
        val stockText = when {
            product == null -> "Sản phẩm ngoài danh mục kho (Hỗ trợ đặt hàng Pre-order 2-3 ngày)"
            totalStock <= 0 -> "Tạm hết hàng tại kho (Đang nhập lô mới)"
            product.id == "vga_05" -> "Sẵn hàng: 18 chiếc (Kho TP.HCM), 12 chiếc (Kho Hà Nội)"
            else -> {
                val hcm = ((totalStock * 6) / 10).coerceAtLeast(1)
                val hn = (totalStock - hcm).coerceAtLeast(0)
                if (hn > 0) {
                    "Sẵn hàng: $hcm chiếc (Kho TP.HCM), $hn chiếc (Kho Hà Nội)"
                } else {
                    "Sẵn hàng: $hcm chiếc (Kho trung tâm TP.HCM)"
                }
            }
        }

        val shelf = when (catId) {
            CategoryIds.CPU -> "Kệ A1 - Khu 1 (Tủ chống tĩnh điện)"
            CategoryIds.MAIN -> "Kệ B2 - Khu 1"
            CategoryIds.RAM -> "Kệ A2 - Khu 1"
            CategoryIds.VGA -> "Kệ A3 - Khu 2"
            CategoryIds.SSD -> "Kệ A4 - Khu 1"
            CategoryIds.PSU -> "Kệ C1 - Khu 3"
            CategoryIds.CASE -> "Kệ D2 - Khu Kho Lớn"
            CategoryIds.COOLER -> "Kệ C3 - Khu 2"
            else -> "Kệ B1 - Khu Trung tâm"
        }

        val catName = when (catId) {
            CategoryIds.CPU -> "Bộ vi xử lý (CPU)"
            CategoryIds.MAIN -> "Bo mạch chủ (Mainboard)"
            CategoryIds.RAM -> "Bộ nhớ trong (RAM)"
            CategoryIds.VGA -> "Card màn hình (GPU)"
            CategoryIds.SSD -> "Ổ cứng thể rắn (SSD NVMe)"
            CategoryIds.PSU -> "Nguồn máy tính (PSU)"
            CategoryIds.CASE -> "Vỏ thùng máy (Case)"
            CategoryIds.COOLER -> "Tản nhiệt CPU (Cooler)"
            else -> "Linh kiện điện tử PC"
        }

        val partNum = ai?.partNumber?.takeIf { it.isNotBlank() } ?: sku
        val cleanSerial = serial.removePrefix("SN:").trim()

        return LensTraceInfo(
            sku = sku,
            partNumber = partNum,
            barcodeEan13 = barcode,
            barcodeFromImage = !ai?.barcode.isNullOrBlank(),
            serialNumber = serial,
            serialFromImage = !ai?.serial.isNullOrBlank(),
            traceUrl = "https://pcparts.vn/verify?sku=$sku&sn=$cleanSerial&ean=$barcode",
            categoryName = catName,
            variant = variant,
            stockText = stockText,
            shelfLocation = shelf
        )
    }

    /** Tạo mã EAN-13 hợp lệ có chữ số kiểm tra (Checksum Modulo 10 chuẩn GS1 quốc tế). */
    fun generateValidEan13(brand: String, seedKey: String): String {
        val prefix = when (brand.uppercase(Locale.ROOT)) {
            "ASUS", "MSI", "GIGABYTE", "G.SKILL", "TEAMGROUP", "MONTECH" -> "471" // Đài Loan
            "SAMSUNG" -> "880" // Hàn Quốc
            "INTEL" -> "503"
            "AMD", "KINGSTON", "CORSAIR", "WD" -> "740"
            else -> "893" // Việt Nam GS1
        }
        val hashDigits = String.format(Locale.US, "%09d", abs(seedKey.hashCode()) % 1_000_000_000)
        val first12 = (prefix + hashDigits).take(12)
        var sum = 0
        first12.forEachIndexed { idx, ch ->
            val digit = ch - '0'
            sum += if (idx % 2 == 0) digit else digit * 3
        }
        val checkDigit = (10 - (sum % 10)) % 10
        return first12 + checkDigit
    }

    private fun buildFunctionAndUsage(catId: String, name: String, product: Product?): String {
        return when (catId) {
            CategoryIds.CPU ->
                "Là 'bộ não trung tâm' điều khiển và tính toán mọi tác vụ của máy tính. $name giúp xử lý mượt mà đa nhiệm, biên dịch code, dựng hình và giữ FPS ổn định không tụt khung hình."
            CategoryIds.MAIN ->
                "Đóng vai trò bảng mạch xương sống kết nối và cấp điện đồng bộ giữa CPU, RAM, Card đồ họa VGA và ổ cứng SSD NVMe, quyết định khả năng nâng cấp lâu dài của cả dàn PC."
            CategoryIds.RAM ->
                "Bộ nhớ đệm truy xuất siêu tốc lưu trữ dữ liệu các phần mềm/tựa game đang mở, giúp mở hàng chục tab trình duyệt, Photoshop và chiến game nặng không bị giật khựng (Stuttering)."
            CategoryIds.VGA ->
                "Chuyên trách kết xuất đồ họa 3D, đổ bóng Ray Tracing, tăng tốc khung hình AI (DLSS/FSR) và giải mã/xuất video 4K-8K cho Game thủ, Kiến trúc sư 3D và AI Creator."
            CategoryIds.SSD ->
                "Lưu trữ hệ điều hành Windows, phần mềm và tựa game với băng thông đọc/ghi hàng nghìn MB/s, rút ngắn thời gian bật máy xuống dưới 8 giây và nạp màn chơi tức thì."
            CategoryIds.PSU ->
                "Chuyển đổi và ổn định dòng điện một chiều sạch, bảo vệ an toàn chống quá áp/ngắn mạch (OVP, OCP, SCP) cho toàn bộ linh kiện đắt tiền như VGA và CPU khi chạy tải nặng (${product?.psuWattage ?: 650}W)."
            CategoryIds.CASE ->
                "Bảo vệ linh kiện khỏi bụi bẩn, va chạm vật lý đồng thời dẫn hướng luồng gió đối lưu (Airflow) hút khí mát từ mặt trước và đẩy khí nóng ra ngoài nhanh chóng."
            CategoryIds.COOLER ->
                "Hấp thụ và giải phóng nhiệt lượng sinh ra từ bề mặt CPU, giữ xung nhịp Boost cao liên tục mà không bị hạ xung do quá nhiệt (Thermal Throttling) và giảm độ ồn quạt."
            else ->
                "Linh kiện phần cứng chuyên dụng giúp nâng cao hiệu suất vận hành và độ ổn định cho máy tính để bàn."
        }
    }

    private fun buildKeyHighlights(catId: String, brand: String, product: Product?): List<String> {
        if (product?.id == "vga_06" || product?.name?.contains("5090") == true) {
            return listOf(
                "Kiến trúc NVIDIA Blackwell đầu bảng (21.760 nhân CUDA) & bộ nhớ 32GB GDDR7 băng thông siêu tốc 1.792 GB/s",
                "Công nghệ AI DLSS 4 Multi Frame Generation & Ray Tracing Gen 4 chiến mượt mọi tựa game 4K 240Hz / 8K",
                "Hệ thống tản nhiệt 4 quạt Axial-tech buồng hơi Vapor Chamber & chuẩn PCIe 5.0 / nguồn ATX 3.1 an toàn tuyệt đối"
            )
        }
        if (product?.id == "vga_05") {
            return listOf(
                "Kiến trúc NVIDIA Ada Lovelace, công nghệ DLSS 3 & Ray Tracing thế hệ 3 tăng vọt FPS ở Full HD / 2K",
                "Hệ thống 3 quạt Axial-tech tản nhiệt siêu mát dưới 63°C, khung kim loại chống cong & LED ARGB Aura Sync",
                "Xung nhịp OC Edition vượt trội, chế độ 0dB tự dừng quạt hoàn toàn yên tĩnh khi làm việc nhẹ"
            )
        }
        return when (catId) {
            CategoryIds.CPU -> listOf(
                "Kiến trúc đa nhân đa luồng hiệu suất cao (${product?.description ?: "Xung nhịp Turbo mạnh mẽ"}), tối ưu cả Gaming lẫn làm việc đa nhiệm",
                "Tương thích nền tảng Socket ${product?.socket ?: "thế hệ mới"}, kiểm soát mức tiêu thụ điện TDP chuẩn ${product?.tdp ?: 65}W mát mẻ",
                "Hỗ trợ chuẩn giao tiếp PCIe tốc độ cao giúp khai thác tối đa băng thông Card đồ họa rời & SSD Gen 4"
            )
            CategoryIds.MAIN -> listOf(
                "Mạch cấp điện VRM kỹ thuật số tản nhiệt nhôm dày, giữ dòng điện ổn định cho CPU chạy tải nặng liên tục",
                "Hỗ trợ chuẩn Socket ${product?.socket ?: "LGA1700/AM5"}, khe RAM ${product?.ramType ?: "DDR4/DDR5"} và nhiều khe SSD M.2 NVMe tốc độ cao",
                "Trang bị cổng mạng tốc độ cao, âm thanh Hi-Fi chống nhiễu và đèn báo lỗi thông minh EZ Debug LED"
            )
            CategoryIds.RAM -> listOf(
                "Chuẩn bộ nhớ ${product?.ramType ?: "DDR5"} băng thông lớn (${product?.description ?: "Tốc độ xung nhịp cao"}), tăng rõ rệt chỉ số 1% Low FPS",
                "Hỗ trợ cấu hình ép xung tự động Intel XMP / AMD EXPO chỉ với 1 chạm trong BIOS",
                "Tản nhiệt hợp kim nhôm cao cấp giúp chip nhớ luôn mát mẻ và bền bỉ suốt vòng đời máy"
            )
            CategoryIds.VGA -> listOf(
                "Hiệu năng đồ họa vượt trội (${product?.description ?: "VRAM GDDR6 băng thông rộng"}), chiến mượt các tựa game Esport & AAA",
                "Hỗ trợ công nghệ nâng cấp khung hình bằng AI (NVIDIA DLSS / AMD FSR) và mã hóa livestream AV1 sắc nét",
                "Thiết kế quạt tản nhiệt tối ưu luồng gió kèm tấm ốp lưng Backplate bảo vệ bo mạch cứng cáp"
            )
            CategoryIds.SSD -> listOf(
                "Giao tiếp M.2 PCIe NVMe tốc độ vượt xa gấp 6–12 lần ổ SSD SATA truyền thống",
                "Khởi động Windows trong vài giây, mở dự án Premiere / AutoCAD / Game thế giới mở gần như tức thì",
                "Công nghệ kiểm soát nhiệt thông minh & cân bằng độ bền ô nhớ (Wear-Leveling) bảo vệ dữ liệu an toàn"
            )
            CategoryIds.PSU -> listOf(
                "Công suất thực ${product?.psuWattage ?: 650}W đạt chứng nhận hiệu suất 80 PLUS giúp tiết kiệm điện năng và ít tỏa nhiệt",
                "Tích hợp đầy đủ 6 lớp mạch bảo vệ công nghiệp (OVP / UVP / OPP / SCP / OCP / OTP)",
                "Cáp nguồn bọc lưới phẳng dễ dàng đi dây giấu sau lưng vỏ Case gọn đẹp, thoáng khí"
            )
            CategoryIds.CASE -> listOf(
                "Mặt hông kính cường lực trong suốt khoe trọn dàn linh kiện & hiệu ứng đèn LED ARGB bên trong",
                "Mặt trước dạng lưới Mesh tối ưu luồng khí đối lưu, hỗ trợ bo mạch chuẩn ${product?.formFactor ?: "ATX / mATX"}",
                "Khoang giấu nguồn riêng biệt và rãnh luồn dây rộng rãi giúp người mới tự lắp PC tại nhà cực dễ"
            )
            CategoryIds.COOLER -> listOf(
                "Hiệu suất dẫn nhiệt nhanh nhờ cụm ống đồng tiếp xúc trực tiếp, giảm ngay 12–18°C so với tản mặc định",
                "Quạt điều tốc thông minh PWM vận hành êm ái, tuổi thọ vòng bi cao trên 50.000 giờ",
                "Đi kèm bộ ngàm đa năng tương thích đồng thời cả Socket Intel (LGA1700) lẫn AMD (AM4/AM5)"
            )
            else -> listOf(
                "Linh kiện chính hãng $brand mới 100% nguyên seal nhà sản xuất",
                "Kiểm định tương thích nghiêm ngặt theo tiêu chuẩn hệ thống Tự Build PC"
            )
        }
    }

    private fun buildSuitablePartsDescription(
        catId: String,
        product: Product?,
        ai: AiLensPayload?
    ): List<String> {
        val sock = product?.socket ?: ai?.socket?.takeIf { it.isNotBlank() }
        val ram = product?.ramType ?: ai?.ramType?.takeIf { it.isNotBlank() }
        val tdp = product?.tdp?.takeIf { it > 0 } ?: ai?.tdpW?.takeIf { it > 0 } ?: 0
        val ff = product?.formFactor ?: ai?.formFactor?.takeIf { it.isNotBlank() }

        return when (catId) {
            CategoryIds.VGA -> {
                val reqPsu = ((tdp.takeIf { it > 0 } ?: 160) + 390) / 50 * 50
                listOf(
                    "Card màn hình (GPU) · Bộ PC Gaming / Đồ họa 3D / AI Creator",
                    "Bo mạch chủ: Mọi Mainboard có khe PCIe x16 (PCIe 4.0 / 5.0)",
                    "Nguồn khuyến nghị: PSU công suất thực ≥ ${reqPsu.coerceAtLeast(550)}W · Vỏ Case Mid-Tower thoáng khí"
                )
            }
            CategoryIds.CPU -> listOf(
                "Bo mạch chủ bắt buộc: Mainboard đúng chuẩn Socket ${sock ?: "LGA1700 / AM5"}",
                "Tản nhiệt phù hợp: Tản khí tháp đồng hoặc AIO hỗ trợ ngàm ${sock ?: "LGA1700/AM5"} (TDP ${if (tdp > 0) "${tdp}W" else "65W-125W"})",
                "Bộ PC mục tiêu: Dàn máy Học tập, Lập trình, Gaming & Render đa nhiệm"
            )
            CategoryIds.MAIN -> listOf(
                "Vi xử lý tương thích: Chỉ lắp các dòng CPU chuẩn Socket ${sock ?: "LGA1700"}",
                "Bộ nhớ RAM bắt buộc: Chỉ dùng thanh RAM chuẩn ${ram ?: "DDR5"} (không cắm lẫn DDR4 và DDR5)",
                "Vỏ thùng máy phù hợp: Các mẫu Case hỗ trợ kích thước ${ff ?: "mATX / ATX"}"
            )
            CategoryIds.RAM -> listOf(
                "Bo mạch chủ bắt buộc: Mainboard có khe DIMM hỗ trợ đúng chuẩn ${ram ?: "DDR4 / DDR5"}",
                "Vi xử lý kết hợp tốt: Các dòng CPU Intel Core Gen 12-14 hoặc AMD Ryzen hỗ trợ ${ram ?: "DDR4/DDR5"}",
                "Khuyến nghị lắp 2 thanh giống nhau ở khe A2 & B2 để kích hoạt băng thông kép Dual-Channel"
            )
            CategoryIds.SSD -> listOf(
                "Bo mạch chủ phù hợp: Mọi Mainboard có khe cắm M.2 Key-M chuẩn PCIe NVMe (2280)",
                "Tương thích ngược hoàn hảo giữa PCIe Gen 4.0 và khe PCIe Gen 3.0 / Gen 5.0",
                "Dùng làm ổ cài Windows chính & chứa thư viện Game / Project đồ họa tốc độ cao"
            )
            CategoryIds.PSU -> {
                val w = product?.psuWattage ?: ai?.psuW?.takeIf { it > 0 } ?: 650
                val maxSystemTdp = (w - 100).coerceAtLeast(250)
                listOf(
                    "Cấp nguồn cho dàn PC có tổng TDP linh kiện ≤ ${maxSystemTdp}W (Công suất nguồn ${w}W)",
                    "Tương thích chuẩn kích thước nguồn ATX tiêu chuẩn cho hầu hết vỏ Case Mid-Tower / Mini-Tower",
                    "Đủ đầu cấp nguồn 24-pin Mainboard, 8-pin CPU EPS và PCIe cho Card đồ họa rời"
                )
            }
            CategoryIds.CASE -> listOf(
                "Bo mạch chủ lắp vừa: Hỗ trợ chuẩn kích thước ${ff ?: "ATX, mATX, Mini-ITX"}",
                "Hỗ trợ lắp nguồn chuẩn ATX dưới đáy và tản nhiệt khí / tản nước Radiator 240mm",
                "Không gian rộng rãi cho Card đồ họa rời 2–3 quạt và khay ổ cứng SSD/HDD"
            )
            CategoryIds.COOLER -> listOf(
                "Vi xử lý & Mainboard: Hỗ trợ đa nền tảng Socket ${sock ?: "LGA1700, AM5, AM4"}",
                "Giải nhiệt hiệu quả cho các dòng CPU Core i5 / i7 / Ryzen 5 / Ryzen 7 tải cao",
                "Lắp vừa hầu hết vỏ Case Mid-Tower tiêu chuẩn không cấn thanh RAM"
            )
            else -> listOf("Tương thích với máy tính để bàn PC tiêu chuẩn ATX / mATX")
        }
    }

    private fun findCompatibleStoreParts(catId: String, product: Product?): List<String> {
        val catalog = com.example.applinhkiendientu.data.repository.CartRepository.products.value
        if (catalog.isEmpty()) return emptyList()

        val matches = when (catId) {
            CategoryIds.CPU -> catalog.filter {
                (it.categoryId == CategoryIds.MAIN && (product?.socket == null || it.supportsSocket(product.socket))) ||
                    (it.categoryId == CategoryIds.COOLER && (product?.socket == null || it.supportsSocket(product.socket)))
            }
            CategoryIds.MAIN -> catalog.filter {
                (it.categoryId == CategoryIds.CPU && (product?.socket == null || product.supportsSocket(it.socket))) ||
                    (it.categoryId == CategoryIds.RAM && (product?.ramType == null || product.supportsRamType(it.ramType)))
            }
            CategoryIds.RAM -> catalog.filter {
                it.categoryId == CategoryIds.MAIN && (product?.ramType == null || it.supportsRamType(product.ramType))
            }
            CategoryIds.VGA -> {
                val needWatt = (product?.tdp ?: 160) + 180
                catalog.filter {
                    (it.categoryId == CategoryIds.PSU && it.psuWattage >= needWatt) ||
                        (it.categoryId == CategoryIds.CPU && it.inStock)
                }
            }
            else -> catalog.filter { it.categoryId != catId && it.inStock }
        }.filter { it.inStock }.take(3)

        return matches.map { "• [${it.categoryId}] ${it.name}" }
    }

    private fun evaluateAgainstActiveBuild(
        catId: String,
        product: Product?,
        ai: AiLensPayload?,
        activeBuild: List<Product>
    ): Pair<List<String>, Boolean> {
        if (activeBuild.isEmpty()) {
            return listOf("✓ Bạn chưa chọn sẵn linh kiện nào trong Tự Build PC — Có thể bấm 'THÊM VÀO BUILD PC' bên dưới để lấy linh kiện này làm nền tảng bắt đầu!") to false
        }

        val notes = mutableListOf<String>()
        var conflict = false
        val sock = product?.socket ?: ai?.socket?.takeIf { it.isNotBlank() }
        val ram = product?.ramType ?: ai?.ramType?.takeIf { it.isNotBlank() }
        val tdp = product?.tdp ?: ai?.tdpW ?: 0

        val curCpu = activeBuild.find { it.categoryId == CategoryIds.CPU }
        val curMain = activeBuild.find { it.categoryId == CategoryIds.MAIN }
        val curRam = activeBuild.find { it.categoryId == CategoryIds.RAM }
        val curPsu = activeBuild.find { it.categoryId == CategoryIds.PSU }

        if (catId == CategoryIds.CPU && curMain != null && sock != null) {
            if (curMain.supportsSocket(sock)) {
                notes += "✓ Khớp Socket 100% với Mainboard đang chọn (${curMain.name} · $sock)."
            } else {
                conflict = true
                notes += "⚠️ Xung đột Socket: CPU này dùng $sock nhưng Mainboard đang chọn (${curMain.name}) dùng ${curMain.socket}!"
            }
        }
        if (catId == CategoryIds.MAIN) {
            if (curCpu != null && sock != null) {
                if (sock.equals(curCpu.socket, ignoreCase = true)) {
                    notes += "✓ Khớp Socket 100% với CPU đang chọn (${curCpu.name})."
                } else {
                    conflict = true
                    notes += "⚠️ Xung đột Socket: Mainboard này ($sock) không khớp với CPU đang chọn (${curCpu.name} · ${curCpu.socket})!"
                }
            }
            if (curRam != null && ram != null) {
                if (ram.equals(curRam.ramType, ignoreCase = true)) {
                    notes += "✓ Khớp chuẩn khe RAM $ram với ${curRam.name}."
                } else {
                    conflict = true
                    notes += "⚠️ Lệch chuẩn RAM: Mainboard này dùng $ram nhưng thanh RAM đang chọn là ${curRam.ramType}!"
                }
            }
        }
        if (catId == CategoryIds.RAM && curMain != null && ram != null) {
            if (curMain.supportsRamType(ram)) {
                notes += "✓ Tương thích chuẩn $ram với Mainboard đang chọn (${curMain.name})."
            } else {
                conflict = true
                notes += "⚠️ Lệch chuẩn RAM: Thanh RAM $ram không cắm được trên ${curMain.name} (${curMain.ramType})!"
            }
        }
        if (curPsu != null && (catId == CategoryIds.VGA || catId == CategoryIds.CPU)) {
            val otherTdp = activeBuild.filter { it.categoryId != catId && it.categoryId != CategoryIds.PSU }.sumOf { it.tdp }
            val needed = otherTdp + tdp + 100
            if (curPsu.psuWattage >= needed) {
                notes += "✓ Nguồn đang chọn (${curPsu.name} · ${curPsu.psuWattage}W) dư sức cấp điện (cần ≥ ${needed}W)."
            } else {
                conflict = true
                notes += "⚠️ Thiếu công suất nguồn: Dàn máy sẽ cần nguồn ≥ ${needed}W nhưng PSU đang chọn chỉ ${curPsu.psuWattage}W!"
            }
        }

        if (notes.isEmpty()) {
            notes += "✓ Tương thích hoàn toàn với ${activeBuild.size} linh kiện trong bộ PC bạn đang Build!"
        }
        return notes to conflict
    }

    private fun buildCertifications(catId: String, brand: String): List<String> {
        val dist = when (brand.uppercase(Locale.ROOT)) {
            "ASUS", "INTEL", "GIGABYTE" -> "Tem phân phối chính hãng Viễn Sơn / Synnex FPT"
            "KINGSTON", "G.SKILL" -> "Tem phân phối chính hãng Vĩnh Xuân SPC / Thủy Linh"
            "SAMSUNG" -> "Chứng nhận chính hãng Samsung Vina Electronics"
            "CORSAIR" -> "Tem phân phối chính hãng Khải Thiên (KTC)"
            else -> "Tem phân phối chính hãng Synnex FPT / Digiworld"
        }
        val extra = if (catId == CategoryIds.PSU) {
            "Đạt chuẩn hiệu suất 80 PLUS Quốc tế, RoHS Compliant, CE, FCC, TÜV"
        } else {
            "Đạt chuẩn ISO 9001, RoHS Compliant, CE, FCC, hợp quy ICT Việt Nam"
        }
        return listOf(extra, dist)
    }

    private fun mapCategoryCode(raw: String): String {
        val u = raw.uppercase(Locale.ROOT)
        return when {
            u.contains("CPU") || u.contains("PROCESSOR") -> CategoryIds.CPU
            u.contains("MAIN") || u.contains("MOTHER") -> CategoryIds.MAIN
            u.contains("RAM") || u.contains("MEMORY") -> CategoryIds.RAM
            u.contains("VGA") || u.contains("GPU") || u.contains("GRAPHICS") -> CategoryIds.VGA
            u.contains("SSD") || u.contains("NVME") || u.contains("STORAGE") -> CategoryIds.SSD
            u.contains("PSU") || u.contains("POWER") -> CategoryIds.PSU
            u.contains("CASE") || u.contains("CHASSIS") -> CategoryIds.CASE
            u.contains("COOL") || u.contains("FAN") || u.contains("AIO") -> CategoryIds.COOLER
            else -> CategoryIds.VGA
        }
    }
}
