@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.data.model

/**
 * Các mô hình dữ liệu chuyên biệt cho tính năng mới "AI Tư vấn & Chat Build PC" (2 bước đồng bộ 2 chiều).
 * Tách hoàn toàn ở file mới để không ảnh hưởng bất kỳ model hay màn hình cũ nào.
 */
enum class ConsultPurpose(
    val code: String,
    val chatChipLabel: String,
    val formChipLabel: String,
    val shortTitle: String
) {
    ESPORTS(
        code = "ESPORTS",
        chatChipLabel = "🎮 Gaming Esports",
        formChipLabel = "🎮 Gaming Esports (LOL, Valorant)",
        shortTitle = "Gaming Esports"
    ),
    GAMING_AAA(
        code = "GAMING_AAA",
        chatChipLabel = "🎮 Chơi game AAA",
        formChipLabel = "🔥 Gaming AAA / Đồ họa 3D",
        shortTitle = "Gaming AAA"
    ),
    RENDER_VIDEO(
        code = "RENDER_VIDEO",
        chatChipLabel = "🎨 Đồ họa & Render",
        formChipLabel = "🎨 Edit Video / Render 2D-3D",
        shortTitle = "Đồ Họa & Render"
    ),
    PROGRAMMING(
        code = "PROGRAMMING",
        chatChipLabel = "💻 Lập trình",
        formChipLabel = "💻 Lập trình / Chạy máy ảo",
        shortTitle = "Lập Trình & Đa Nhiệm"
    ),
    OFFICE(
        code = "OFFICE",
        chatChipLabel = "🏢 Văn phòng",
        formChipLabel = "🏢 Văn phòng / Học tập",
        shortTitle = "Văn Phòng & Học Tập"
    );

    companion object {
        fun fromCode(code: String): ConsultPurpose? =
            entries.firstOrNull { it.code.equals(code.trim(), ignoreCase = true) }
    }
}

/**
 * Hồ sơ nhu cầu của khách được trích xuất tự động từ cuộc trò chuyện AI (Bước 1)
 * và liên kết đồng bộ 2 chiều với Form chỉnh sửa (Bước 2).
 */
data class ConsultProfile(
    val purposes: Set<ConsultPurpose> = emptySet(),
    val budgetMillion: Float = 18.5f,
    val hasExplicitBudget: Boolean = false,
    val extraNote: String = "",
    val resolution: String = "1080p"
) {
    val budgetVnd: Long
        get() = (budgetMillion * 1_000_000f).toLong()
}

/**
 * Bộ cấu hình đề xuất hoàn chỉnh (chỉ lấy từ các linh kiện CÓ THẬT và SẴN HÀNG trong SQLite).
 */
data class AiBuildRecommendation(
    val buildTitle: String,
    val selectedProducts: List<Product>,
    val totalPrice: Long,
    val targetBudgetVnd: Long,
    val matchPercent: Int,
    val matchBullet: String,
    val reasonBullet: String,
    val compatibilityBullet: String,
    val fpsBullet: String,
    val engineSourceLabel: String
) {
    val productIds: List<String>
        get() = selectedProducts.map { it.id }

    /** Chênh lệch so với ngân sách mục tiêu (> 0 là tiết kiệm/dư ngân sách, < 0 là vượt ngân sách). */
    val budgetSavedVnd: Long
        get() = targetBudgetVnd - totalPrice

    /** Dòng tóm tắt ngắn gọn hiển thị trong Thẻ Đề Xuất ở khung Chat (CPU | VGA | RAM | SSD | Nguồn). */
    val shortSpecSummary: String
        get() {
            val byCat = selectedProducts.associateBy { it.categoryId }
            val parts = mutableListOf<String>()
            byCat[CategoryIds.CPU]?.let { parts += compactHardwareName(it.name) }
            byCat[CategoryIds.VGA]?.let { parts += compactHardwareName(it.name) }
            byCat[CategoryIds.RAM]?.let { parts += compactRamLabel(it.name) }
            byCat[CategoryIds.SSD]?.let { parts += compactSsdLabel(it.name) }
            byCat[CategoryIds.PSU]?.let {
                val w = if (it.psuWattage > 0) "${it.psuWattage}W" else compactHardwareName(it.name)
                parts += "Nguồn $w"
            }
            return parts.joinToString(" | ")
        }

    private fun compactHardwareName(raw: String): String {
        return raw
            .replace("Card đồ họa ", "", ignoreCase = true)
            .replace("ASUS ROG Strix GeForce ", "", ignoreCase = true)
            .replace("ASUS ROG Astral GeForce ", "ROG ", ignoreCase = true)
            .replace("GIGABYTE GeForce ", "", ignoreCase = true)
            .replace("ASUS TUF Gaming GeForce ", "TUF ", ignoreCase = true)
            .replace("MSI GeForce ", "MSI ", ignoreCase = true)
            .replace("GIGABYTE ", "", ignoreCase = true)
            .replace("ASUS DUAL ", "", ignoreCase = true)
            .replace("Sapphire PULSE ", "", ignoreCase = true)
            .replace("WINDFORCE OC ", "", ignoreCase = true)
            .replace("GAMING X TRIO ", "", ignoreCase = true)
            .replace("GAMING TRIO OC ", "", ignoreCase = true)
            .replace("EAGLE OC ", "", ignoreCase = true)
            .replace("GDDR6X", "", ignoreCase = true)
            .replace("GDDR6", "", ignoreCase = true)
            .replace("GDDR7", "", ignoreCase = true)
            .replace("Core ", "", ignoreCase = true)
            .replace("\\s+".toRegex(), " ")
            .trim()
    }

    private fun compactRamLabel(raw: String): String {
        val cap = Regex("(16GB|32GB|64GB)", RegexOption.IGNORE_CASE).find(raw)?.value?.uppercase() ?: "16GB"
        val ddr = Regex("(DDR4|DDR5)", RegexOption.IGNORE_CASE).find(raw)?.value?.uppercase().orEmpty()
        return if (ddr.isNotEmpty()) "RAM $cap $ddr" else "RAM $cap"
    }

    private fun compactSsdLabel(raw: String): String {
        val cap = Regex("(500GB|1TB|2TB|256GB)", RegexOption.IGNORE_CASE).find(raw)?.value?.uppercase() ?: "500GB"
        return "SSD $cap"
    }
}

/**
 * Một lượt tin nhắn trong phiên tư vấn AI (dùng chung cho cả `AiConsultActivity` và Popup Bong bóng AI).
 */
data class AiConsultMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val quickChips: List<String> = emptyList(),
    val selectedChip: String? = null,
    val recommendation: AiBuildRecommendation? = null,
    val timestampMs: Long = System.currentTimeMillis()
)
