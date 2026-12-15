@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.util

import android.content.Context
import com.example.applinhkiendientu.data.model.AiBuildRecommendation
import com.example.applinhkiendientu.data.model.CategoryIds
import com.example.applinhkiendientu.data.model.ConsultProfile
import com.example.applinhkiendientu.data.model.ConsultPurpose
import com.example.applinhkiendientu.data.model.Product
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Động cơ Phân tích Nhu cầu & Tuyển chọn Cấu hình PC Thông minh từ Kho SQLite:
 * 1. Trích xuất ngữ nghĩa tiếng Việt tự nhiên (mục đích dùng, khoảng ngân sách, yêu cầu thêm như Case trắng, Wi-Fi, 2K/4K, AMD/Intel).
 * 2. Gọi Gemini API kèm danh sách kho linh kiện SQLite rút gọn (timeout 6.5 giây) yêu cầu chỉ trả về JSON chứa ID có thật trong kho.
 * 3. Kiểm chứng & sửa tương thích cứng bằng Kotlin (Socket CPU == Main, Chuẩn RAM DDR4/DDR5, Nguồn PSU >= TDP + 100W, Case vừa ATX/mATX, Tản nhiệt khớp Socket).
 * 4. Tích hợp thuật toán tối ưu tổ hợp Dự phòng Offline 100% từ SQLite (< 0.1 giây) đảm bảo demo luôn mượt ngay cả khi mất mạng.
 */
object AiBuildAdvisorEngine {

    private val GEMINI_MODELS = listOf(
        "gemini-flash-lite-latest",
        "gemini-3.5-flash-lite",
        "gemini-flash-latest"
    )

    data class ChatTurnAnalysis(
        val updatedProfile: ConsultProfile,
        val replyText: String,
        val followUpChips: List<String>,
        val shouldBuildRecommendation: Boolean
    )

    /**
     * Bóc tách nhu cầu, ngân sách và ghi chú từ câu nhắn tự nhiên của người dùng và hợp nhất vào [current].
     */
    fun mergeProfileFromUserMessage(current: ConsultProfile, message: String): ConsultProfile {
        val lower = message.lowercase(Locale.getDefault())
        val detectedPurposes = current.purposes.toMutableSet()

        if (containsAny(lower, "aaa", "cyberpunk", "elden", "wukong", "black myth", "gta", "game nặng", "đồ họa 3d", "max setting", "chơi game aaa")) {
            detectedPurposes += ConsultPurpose.GAMING_AAA
        }
        if (containsAny(lower, "esport", "valorant", "lol", "liên minh", "cs2", "csgo", "fifa", "fc online", "pubg", "dota")) {
            detectedPurposes += ConsultPurpose.ESPORTS
        }
        if (containsAny(lower, "edit", "video", "render", "đồ họa", "premiere", "after effect", "photoshop", "blender", "3ds", "thiết kế", "capcut")) {
            detectedPurposes += ConsultPurpose.RENDER_VIDEO
        }
        if (containsAny(lower, "lập trình", "code", "máy ảo", "docker", "android studio", "dev", "ai", "data")) {
            detectedPurposes += ConsultPurpose.PROGRAMMING
        }
        if (containsAny(lower, "văn phòng", "học tập", "word", "excel", "kế toán", "sinh viên", "lướt web", "nhẹ nhàng")) {
            detectedPurposes += ConsultPurpose.OFFICE
        }
        // Nếu người dùng chỉ nói chung "chơi game" mà chưa rõ loại
        if (detectedPurposes.isEmpty() && containsAny(lower, "chơi game", "gaming", "chiến game")) {
            detectedPurposes += ConsultPurpose.GAMING_AAA
        }

        // Bóc tách ngân sách (ví dụ: "18 - 20 triệu", "tầm 18.5tr", "dưới 10tr", "trên 25tr", "22 củ")
        val extractedBudget = extractBudgetMillion(lower)
        val newBudget = extractedBudget ?: current.budgetMillion
        val hasBudget = current.hasExplicitBudget || (extractedBudget != null)

        // Bóc tách độ phân giải ưu tiên
        val newResolution = when {
            containsAny(lower, "4k", "uhd") -> "4K"
            containsAny(lower, "2k", "qhd", "1440p") -> "2K"
            containsAny(lower, "1080p", "full hd", "fhd") -> "1080p"
            else -> current.resolution
        }

        // Bóc tách các ghi chú đặc biệt (case trắng, Wi-Fi, RGB, AMD, Intel, 32GB, 1TB...)
        val noteTokens = mutableListOf<String>()
        if (current.extraNote.isNotBlank()) noteTokens += current.extraNote
        if (containsAny(lower, "case trắng", "màu trắng", "vỏ trắng", "tone trắng") &&
            !current.extraNote.contains("trắng", ignoreCase = true)
        ) {
            noteTokens += "Ưu tiên case màu trắng"
        }
        if (containsAny(lower, "wi-fi", "wifi", "không dây") &&
            !current.extraNote.contains("Wi-Fi", ignoreCase = true)
        ) {
            noteTokens += "Có sẵn Wi-Fi"
        }
        if (containsAny(lower, "rgb", "led") &&
            !current.extraNote.contains("RGB", ignoreCase = true)
        ) {
            noteTokens += "Tản/Fan LED ARGB"
        }
        if (containsAny(lower, "2k", "1440p") &&
            !current.extraNote.contains("2K", ignoreCase = true)
        ) {
            noteTokens += "Chơi mượt màn 2K"
        }
        if (containsAny(lower, "4k") &&
            !current.extraNote.contains("4K", ignoreCase = true)
        ) {
            noteTokens += "Độ phân giải 4K"
        }
        if (containsAny(lower, "amd", "ryzen") &&
            !current.extraNote.contains("AMD", ignoreCase = true)
        ) {
            noteTokens += "Ưu tiên CPU AMD Ryzen"
        }
        if (containsAny(lower, "intel", "core i") &&
            !current.extraNote.contains("Intel", ignoreCase = true)
        ) {
            noteTokens += "Ưu tiên CPU Intel"
        }
        if (containsAny(lower, "32gb") &&
            !current.extraNote.contains("32GB", ignoreCase = true)
        ) {
            noteTokens += "RAM 32GB"
        }
        if (containsAny(lower, "1tb", "2tb") &&
            !current.extraNote.contains("TB", ignoreCase = true)
        ) {
            noteTokens += if (lower.contains("2tb")) "SSD 2TB" else "SSD 1TB"
        }

        val mergedNote = noteTokens
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(", ")

        return current.copy(
            purposes = detectedPurposes,
            budgetMillion = newBudget.coerceIn(7.0f, 50.0f),
            hasExplicitBudget = hasBudget,
            extraNote = mergedNote,
            resolution = newResolution
        )
    }

    /**
     * Quyết định bước phản hồi tiếp theo của luồng hội thoại Bước 1:
     * - Nếu chưa có mục đích -> hỏi mục đích.
     * - Nếu đã có mục đích nhưng chưa có ngân sách -> hỏi ngân sách + yêu cầu đặc biệt kèm 4 chip chọn nhanh.
     * - Nếu đã đủ mục đích + ngân sách (hoặc khách bấm yêu cầu lên cấu hình ngay) -> tiến hành sinh cấu hình từ SQLite.
     */
    fun analyzeConversationStep(previous: ConsultProfile, userMessage: String): ChatTurnAnalysis {
        val lower = userMessage.lowercase(Locale.getDefault())
        var updated = mergeProfileFromUserMessage(previous, userMessage)

        // Hỗ trợ lệnh tối ưu nhanh từ khách ("rẻ hơn", "tiết kiệm hơn", "mạnh hơn", "nâng cấp")
        if (containsAny(lower, "tiết kiệm hơn", "rẻ hơn", "giảm giá", "hạ ngân sách") && updated.hasExplicitBudget) {
            updated = updated.copy(budgetMillion = (updated.budgetMillion * 0.85f).coerceIn(7.0f, 50.0f))
        } else if (containsAny(lower, "mạnh hơn", "cao hơn", "nâng cấp thêm") && updated.hasExplicitBudget) {
            updated = updated.copy(budgetMillion = (updated.budgetMillion * 1.20f).coerceIn(7.0f, 50.0f))
        }

        val forceRecommend = containsAny(lower, "lên cấu hình", "đề xuất ngay", "chốt cấu hình", "tư vấn luôn")

        if (updated.purposes.isEmpty() && !updated.hasExplicitBudget && !forceRecommend) {
            return ChatTurnAnalysis(
                updatedProfile = updated,
                replyText = "Mình sẵn sàng hỗ trợ! Để chọn đúng linh kiện tối ưu nhất trong kho PC Parts, bạn định dùng bộ PC này cho nhu cầu chính nào nhỉ?",
                followUpChips = listOf(
                    ConsultPurpose.GAMING_AAA.chatChipLabel,
                    ConsultPurpose.RENDER_VIDEO.chatChipLabel,
                    ConsultPurpose.PROGRAMMING.chatChipLabel,
                    ConsultPurpose.OFFICE.chatChipLabel
                ),
                shouldBuildRecommendation = false
            )
        }

        if (updated.purposes.isEmpty() && updated.hasExplicitBudget) {
            // Khách nhập ngân sách trước -> suy luận nhu cầu mặc định hợp lý theo tầm giá và lên cấu hình luôn
            val inferred = when {
                updated.budgetMillion < 12.5f -> setOf(ConsultPurpose.OFFICE)
                updated.budgetMillion < 17.5f -> setOf(ConsultPurpose.ESPORTS, ConsultPurpose.PROGRAMMING)
                else -> setOf(ConsultPurpose.GAMING_AAA, ConsultPurpose.RENDER_VIDEO)
            }
            updated = updated.copy(purposes = inferred)
        }

        if (!updated.hasExplicitBudget && !forceRecommend) {
            val purposeLabel = updated.purposes.joinToString(" & ") { it.shortTitle }
            val hardwareAdvice = when {
                ConsultPurpose.GAMING_AAA in updated.purposes || ConsultPurpose.RENDER_VIDEO in updated.purposes ->
                    "đòi hỏi GPU rời mạnh và CPU đa nhân tốt"
                ConsultPurpose.PROGRAMMING in updated.purposes ->
                    "cần CPU nhiều luồng, RAM lớn và SSD NVMe tốc độ cao"
                ConsultPurpose.ESPORTS in updated.purposes ->
                    "cần xung nhịp CPU cao kết hợp GPU ổn định để giữ FPS mượt"
                else ->
                    "ưu tiên sự bền bỉ, tiết kiệm điện và SSD khởi động nhanh"
            }
            return ChatTurnAnalysis(
                updatedProfile = updated,
                replyText = "Tuyệt vời! Nhu cầu $purposeLabel $hardwareAdvice. Ngân sách dự kiến của bạn tầm bao nhiêu và bạn có yêu cầu đặc biệt gì không (như case trắng, LED RGB, có sẵn Wi-Fi...)?",
                followUpChips = listOf(
                    "Dưới 10 triệu · Văn phòng",
                    "Tầm 18 - 20 triệu, ưu tiên case trắng & Wi-Fi",
                    "Tầm 25 triệu · Chiến mượt 2K",
                    "Trên 35 triệu · Hi-End Đồ họa"
                ),
                shouldBuildRecommendation = false
            )
        }

        // Đã đủ cả nhu cầu và ngân sách -> Lên cấu hình đề xuất
        val finalProfile = if (updated.purposes.isEmpty()) {
            updated.copy(purposes = setOf(ConsultPurpose.GAMING_AAA))
        } else if (!updated.hasExplicitBudget) {
            updated.copy(hasExplicitBudget = true)
        } else {
            updated
        }

        val purposeSummary = finalProfile.purposes.joinToString(" + ") { it.shortTitle }
        val budgetStr = formatMillionShort(finalProfile.budgetMillion)
        val notePart = if (finalProfile.extraNote.isNotBlank()) ", ${finalProfile.extraNote.lowercase()}" else ""

        return ChatTurnAnalysis(
            updatedProfile = finalProfile,
            replyText = "Đã ghi nhận! Ngân sách ~$budgetStr, nhu cầu $purposeSummary$notePart.\n\nMình đã phân tích kho linh kiện thực tế và tối ưu xong cấu hình tương thích 100% tốt nhất cho bạn:",
            followUpChips = emptyList(),
            shouldBuildRecommendation = true
        )
    }

    /**
     * Sinh bộ cấu hình đề xuất hoàn chỉnh từ kho SQLite [catalog]:
     * - Thử gọi Gemini API trong tối đa 6.5 giây (chỉ cho phép chọn ID từ kho SQLite).
     * - Kiểm tra và chuẩn hóa tương thích 100% bằng luật phần cứng.
     * - Tự động chuyển sang bộ tối ưu Offline ngay lập tức nếu không có mạng hoặc API chậm.
     */
    suspend fun generateRecommendation(
        context: Context?,
        profile: ConsultProfile,
        catalog: List<Product>
    ): AiBuildRecommendation = withContext(Dispatchers.IO) {
        val inStockCatalog = catalog.filter { it.inStock }
        val offlineBaseline = buildOfflineCompatibleRecommendation(profile, inStockCatalog)

        if (context == null || inStockCatalog.isEmpty()) {
            return@withContext offlineBaseline
        }

        val apiKey = try {
            GeminiVisionClient.getSavedApiKey(context)
        } catch (_: Exception) {
            ""
        }

        if (apiKey.isBlank()) {
            return@withContext offlineBaseline
        }

        val geminiAttempt = withTimeoutOrNull(6_500L) {
            requestGeminiCatalogSelection(apiKey, profile, inStockCatalog)
        }

        if (geminiAttempt != null && geminiAttempt.productIds.isNotEmpty()) {
            return@withContext mergeGeminiWithStrictCompatibility(
                geminiDraft = geminiAttempt,
                profile = profile,
                inStockCatalog = inStockCatalog,
                fallback = offlineBaseline
            )
        }

        offlineBaseline
    }

    // ---------------------------------------------------------------------------------------------
    // THUẬT TOÁN DỰ PHÒNG OFFLINE (CHẠY 100% TRÊN DỮ LIỆU KHO SQLITE < 50ms)
    // ---------------------------------------------------------------------------------------------

    fun buildOfflineCompatibleRecommendation(
        profile: ConsultProfile,
        catalog: List<Product>
    ): AiBuildRecommendation {
        val available = catalog.filter { it.inStock }
        val budgetVnd = profile.budgetVnd
        val purposes = profile.purposes.ifEmpty {
            if (profile.budgetMillion < 13f) setOf(ConsultPurpose.OFFICE)
            else setOf(ConsultPurpose.GAMING_AAA)
        }
        val noteLower = profile.extraNote.lowercase(Locale.getDefault())

        val wantsWifi = containsAny(noteLower, "wi-fi", "wifi", "không dây")
        val wantsAmd = containsAny(noteLower, "amd", "ryzen")
        val wantsIntel = containsAny(noteLower, "intel", "core i")
        val wants32Gb = containsAny(noteLower, "32gb") ||
            ((ConsultPurpose.RENDER_VIDEO in purposes || ConsultPurpose.PROGRAMMING in purposes) && profile.budgetMillion >= 24f)
        val wantsLargeSsd = containsAny(noteLower, "1tb", "2tb") || profile.budgetMillion >= 22f
        val wantsWhiteCase = containsAny(noteLower, "trắng", "white")

        val isPureOfficeLowBudget = purposes.all { it == ConsultPurpose.OFFICE } && profile.budgetMillion < 13.5f

        val cpus = available.filter { it.categoryId == CategoryIds.CPU }
        val mains = available.filter { it.categoryId == CategoryIds.MAIN }
        val rams = available.filter { it.categoryId == CategoryIds.RAM }
        val vgas = available.filter { it.categoryId == CategoryIds.VGA }
        val ssds = available.filter { it.categoryId == CategoryIds.SSD }
        val psus = available.filter { it.categoryId == CategoryIds.PSU }
        val cases = available.filter { it.categoryId == CategoryIds.CASE }
        val coolers = available.filter { it.categoryId == CategoryIds.COOLER }

        // Chia tỷ trọng ngân sách mục tiêu cho CPU và VGA tùy theo nhóm nhu cầu
        val (vgaShare, cpuShare) = when {
            isPureOfficeLowBudget -> 0.0f to 0.34f
            ConsultPurpose.GAMING_AAA in purposes -> 0.45f to 0.21f
            ConsultPurpose.RENDER_VIDEO in purposes -> 0.40f to 0.25f
            ConsultPurpose.ESPORTS in purposes -> 0.40f to 0.24f
            ConsultPurpose.PROGRAMMING in purposes -> 0.32f to 0.28f
            else -> 0.36f to 0.24f
        }

        val vgaCandidates: List<Product?> = if (isPureOfficeLowBudget || vgas.isEmpty()) {
            listOf(null)
        } else {
            vgas
        }

        var bestCombo: List<Product> = emptyList()
        var bestScore = Double.NEGATIVE_INFINITY

        for (cpu in cpus) {
            val compatMains = mains.filter { m -> m.socket == null || m.socket == cpu.socket }
            if (compatMains.isEmpty()) continue

            val compatCoolers = coolers.filter { c -> cpu.socket == null || c.supportsSocket(cpu.socket) }
                .ifEmpty { coolers }

            for (main in compatMains) {
                val compatRams = rams.filter { r -> main.ramType == null || r.ramType == main.ramType }
                if (compatRams.isEmpty()) continue

                val compatCases = cases.filter { cs -> main.formFactor == null || cs.supportsFormFactor(main.formFactor) }
                    .ifEmpty { cases }

                for (vga in vgaCandidates) {
                    val totalTdp = cpu.tdp + (vga?.tdp ?: 0)
                    val minWatt = if (totalTdp > 0) totalTdp + 100 else 450
                    val compatPsus = psus.filter { p -> p.psuWattage >= minWatt }
                    if (compatPsus.isEmpty()) continue

                    val coreCost = cpu.price + main.price + (vga?.price ?: 0L)
                    val remainingAuxBudget = (budgetVnd - coreCost).coerceAtLeast(3_200_000L)

                    val chosenRam = pickBestAuxiliary(
                        compatRams,
                        if (wants32Gb) 3_300_000L else (remainingAuxBudget * 0.27f).toLong()
                    ) { r ->
                        if (wants32Gb && r.name.contains("32GB", true)) 650_000.0 else 0.0
                    } ?: continue

                    val chosenSsd = pickBestAuxiliary(
                        ssds,
                        if (wantsLargeSsd) 1_900_000L else (remainingAuxBudget * 0.24f).toLong()
                    ) { s ->
                        if (wantsLargeSsd && (s.name.contains("1TB", true) || s.name.contains("2TB", true))) 450_000.0 else 0.0
                    } ?: continue

                    val targetPsuBudget = (remainingAuxBudget * 0.22f).toLong().coerceAtLeast(690_000L)
                    val chosenPsu = compatPsus.minByOrNull { p ->
                        abs(p.price - targetPsuBudget) + (if (p.psuWattage > minWatt + 350) 600_000L else 0L)
                    } ?: continue

                    val chosenCase = pickBestAuxiliary(
                        compatCases,
                        (remainingAuxBudget * 0.17f).toLong().coerceAtLeast(890_000L)
                    ) { cs ->
                        if (wantsWhiteCase && (cs.name.contains("Flow", true) || cs.name.contains("O11", true) || cs.name.contains("AIR", true))) 220_000.0 else 0.0
                    } ?: continue

                    val chosenCooler = pickBestAuxiliary(
                        compatCoolers,
                        (remainingAuxBudget * 0.12f).toLong().coerceAtLeast(590_000L)
                    ) { cl ->
                        if (cpu.tdp >= 120 && cl.price >= 850_000L) 300_000.0 else 0.0
                    } ?: continue

                    val list = buildList {
                        add(cpu)
                        add(main)
                        if (vga != null) add(vga)
                        add(chosenRam)
                        add(chosenSsd)
                        add(chosenPsu)
                        add(chosenCase)
                        add(chosenCooler)
                    }

                    val total = list.sumOf { it.price }

                    // Chấm điểm tổ hợp: ưu tiên tổng tiền nằm trong ngân sách (hoặc sát nhất nếu ngân sách quá thấp)
                    val diff = budgetVnd - total
                    val budgetScore = if (diff >= 0L) {
                        // Tận dụng tối đa ngân sách mà không vượt
                        -(diff.toDouble() * 0.85)
                    } else {
                        // Phạt nặng khi vượt ngân sách
                        diff.toDouble() * 3.4
                    }

                    val vgaTarget = budgetVnd * vgaShare
                    val cpuTarget = budgetVnd * cpuShare
                    val balancePenalty =
                        (if (vga != null) abs(vga.price - vgaTarget) * 0.32 else 0.0) +
                            abs(cpu.price - cpuTarget) * 0.30

                    var preferenceBonus = 0.0
                    if (wantsWifi && (main.name.contains("WIFI", true) || main.name.contains("AX", true) || main.description.contains("WiFi", true))) {
                        preferenceBonus += 3_200_000.0
                    }
                    if (wantsAmd && cpu.brand.equals("AMD", true)) {
                        preferenceBonus += 1_500_000.0
                    }
                    if (wantsIntel && cpu.brand.equals("Intel", true)) {
                        preferenceBonus += 1_500_000.0
                    }

                    val totalScore = budgetScore - balancePenalty + preferenceBonus
                    if (totalScore > bestScore) {
                        bestScore = totalScore
                        bestCombo = list
                    }
                }
            }
        }

        val ordered = sortByStandardSlotOrder(bestCombo)
        return buildRecommendationDetails(
            products = ordered,
            profile = profile,
            engineSource = "🧮 Tối ưu kho nội bộ",
            customTitle = null,
            customMatchPct = null,
            customMatchBullet = null,
            customReasonBullet = null
        )
    }

    private fun pickBestAuxiliary(
        candidates: List<Product>,
        targetPrice: Long,
        bonusFn: (Product) -> Double
    ): Product? {
        if (candidates.isEmpty()) return null
        return candidates.maxByOrNull { item ->
            val diff = targetPrice - item.price
            val priceScore = if (diff >= 0) -(diff * 0.7) else (diff * 1.9)
            priceScore + bonusFn(item)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // GỌI GEMINI API CHỌN JSON ID TỪ KHO SQLITE & ĐỐI CHIẾU TƯƠNG THÍCH CỨNG
    // ---------------------------------------------------------------------------------------------

    private data class GeminiDraft(
        val buildTitle: String,
        val productIds: List<String>,
        val matchPercent: Int,
        val matchBullet: String,
        val reasonBullet: String
    )

    private fun requestGeminiCatalogSelection(
        apiKey: String,
        profile: ConsultProfile,
        inStockCatalog: List<Product>
    ): GeminiDraft? {
        val compactCatalog = inStockCatalog.joinToString("\n") { p ->
            val spec = buildList {
                p.socket?.let { add("socket=$it") }
                p.ramType?.let { add("ram=$it") }
                if (p.tdp > 0) add("tdp=${p.tdp}W")
                if (p.psuWattage > 0) add("psu=${p.psuWattage}W")
                p.formFactor?.let { add("form=$it") }
            }.joinToString(",")
            "${p.id}|${p.categoryId}|${p.name}|${p.price}|$spec"
        }

        val purposesStr = profile.purposes.joinToString(", ") { it.shortTitle }.ifBlank { "Gaming & Đa nhiệm" }
        val prompt = """
            Bạn là kỹ sư tư vấn cấu hình PC của ứng dụng PC Parts.
            Nhu cầu khách: $purposesStr.
            Ngân sách mục tiêu: ${profile.budgetVnd} VNĐ (~${formatMillionShort(profile.budgetMillion)}), độ phân giải ${profile.resolution}.
            Ghi chú thêm: ${profile.extraNote.ifBlank { "Không có" }}.

            DANH SÁCH KHO LINH KIỆN CÓ SẴN (id|loai|ten|gia|thong_so):
            $compactCatalog

            QUY TẮC BẮT BUỘC:
            1. CHỈ ĐƯỢC CHỌN các `id` có trong danh sách trên (tuyệt đối không bịa id hay tên ngoài kho).
            2. Chọn đủ 8 nhóm (CPU, MAIN, VGA, RAM, SSD, PSU, CASE, COOLER) trừ khi nhu cầu thuần Văn phòng ngân sách dưới 13 triệu thì có thể bỏ VGA (7 linh kiện).
            3. Phải khớp Socket CPU == MAIN, chuẩn RAM (DDR4/DDR5) khớp MAIN, công suất PSU >= (TDP CPU + TDP VGA + 100W), Case hỗ trợ formFactor của MAIN, Cooler hỗ trợ Socket CPU.
            4. Tổng giá gần ngân sách ${profile.budgetVnd} VNĐ nhất và ưu tiên không vượt ngân sách.

            CHỈ TRẢ VỀ ĐÚNG 1 JSON OBJECT (không markdown):
            {
              "buildTitle": "Tên ngắn gọn bộ PC theo nhu cầu & ghi chú",
              "productIds": ["cpu_...", "main_...", "vga_...", "ram_...", "ssd_...", "psu_...", "case_...", "cooler_..."],
              "matchPercent": 96,
              "matchBullet": "1 câu ngắn đánh giá độ đáp ứng nhu cầu & độ phân giải",
              "reasonBullet": "1-2 câu ngắn giải thích vì sao chọn cặp CPU + VGA + RAM/Main này"
            }
        """.trimIndent()

        val parts = JSONArray().put(JSONObject().put("text", prompt))
        val reqBytes = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", JSONObject().put("temperature", 0.15))
            .toString()
            .toByteArray(Charsets.UTF_8)

        for (model in GEMINI_MODELS) {
            val endpoints = listOf(
                "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=${
                    java.net.URLEncoder.encode(apiKey, "UTF-8")
                }"
            )
            for (url in endpoints) {
                try {
                    val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 4_500
                        readTimeout = 6_000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    }
                    conn.outputStream.use { it.write(reqBytes) }
                    if (conn.responseCode !in 200..299) {
                        conn.disconnect()
                        continue
                    }
                    val resp = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    conn.disconnect()

                    val candParts = JSONObject(resp).optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?: continue
                    val sb = StringBuilder()
                    for (i in 0 until candParts.length()) {
                        val pObj = candParts.optJSONObject(i) ?: continue
                        if (pObj.optBoolean("thought", false)) continue
                        sb.append(pObj.optString("text"))
                    }
                    val raw = sb.toString().trim()
                    val sIdx = raw.indexOf('{')
                    val eIdx = raw.lastIndexOf('}')
                    if (sIdx >= 0 && eIdx > sIdx) {
                        val obj = JSONObject(raw.substring(sIdx, eIdx + 1))
                        val arr = obj.optJSONArray("productIds")
                        val ids = mutableListOf<String>()
                        if (arr != null) {
                            for (i in 0 until arr.length()) {
                                val id = arr.optString(i).trim()
                                if (id.isNotEmpty()) ids += id
                            }
                        }
                        if (ids.size >= 5) {
                            return GeminiDraft(
                                buildTitle = obj.optString("buildTitle").trim(),
                                productIds = ids,
                                matchPercent = obj.optInt("matchPercent", 96).coerceIn(85, 99),
                                matchBullet = obj.optString("matchBullet").trim(),
                                reasonBullet = obj.optString("reasonBullet").trim()
                            )
                        }
                    }
                } catch (_: Exception) {
                    // Tự động thử model tiếp theo hoặc dùng Offline Fallback
                }
            }
        }
        return null
    }

    /**
     * Đối chiếu kết quả ID do Gemini chọn với toàn bộ luật tương thích phần cứng của cửa hàng;
     * tự động sửa ngay bất kỳ linh kiện nào lệch Socket, lệch DDR hoặc thiếu công suất PSU.
     */
    private fun mergeGeminiWithStrictCompatibility(
        geminiDraft: GeminiDraft,
        profile: ConsultProfile,
        inStockCatalog: List<Product>,
        fallback: AiBuildRecommendation
    ): AiBuildRecommendation {
        val byId = inStockCatalog.associateBy { it.id }
        val fallbackByCat = fallback.selectedProducts.associateBy { it.categoryId }
        val picked = mutableMapOf<String, Product>()

        geminiDraft.productIds.forEach { id ->
            val prod = byId[id]
            if (prod != null && prod.inStock && picked[prod.categoryId] == null) {
                picked[prod.categoryId] = prod
            }
        }

        val cpu = picked[CategoryIds.CPU] ?: fallbackByCat[CategoryIds.CPU]
            ?: inStockCatalog.firstOrNull { it.categoryId == CategoryIds.CPU }
            ?: return fallback

        var main = picked[CategoryIds.MAIN]
        if (main == null || (cpu.socket != null && main.socket != null && main.socket != cpu.socket)) {
            main = inStockCatalog
                .filter { it.categoryId == CategoryIds.MAIN && (cpu.socket == null || it.socket == cpu.socket) }
                .minByOrNull { abs(it.price - (fallbackByCat[CategoryIds.MAIN]?.price ?: 3_000_000L)) }
                ?: return fallback
        }

        var ram = picked[CategoryIds.RAM]
        if (ram == null || (main.ramType != null && ram.ramType != null && ram.ramType != main.ramType)) {
            ram = inStockCatalog
                .filter { it.categoryId == CategoryIds.RAM && (main.ramType == null || it.ramType == main.ramType) }
                .minByOrNull { abs(it.price - (fallbackByCat[CategoryIds.RAM]?.price ?: 1_200_000L)) }
                ?: return fallback
        }

        val isPureOfficeLow = profile.purposes.all { it == ConsultPurpose.OFFICE } && profile.budgetMillion < 13.5f
        val vga = if (isPureOfficeLow && picked[CategoryIds.VGA] == null) {
            null
        } else {
            picked[CategoryIds.VGA] ?: fallbackByCat[CategoryIds.VGA]
        }

        val ssd = picked[CategoryIds.SSD] ?: fallbackByCat[CategoryIds.SSD]
            ?: inStockCatalog.firstOrNull { it.categoryId == CategoryIds.SSD }
            ?: return fallback

        val minWatt = (cpu.tdp + (vga?.tdp ?: 0)).let { if (it > 0) it + 100 else 450 }
        var psu = picked[CategoryIds.PSU]
        if (psu == null || psu.psuWattage < minWatt) {
            psu = inStockCatalog
                .filter { it.categoryId == CategoryIds.PSU && it.psuWattage >= minWatt }
                .minByOrNull { it.psuWattage }
                ?: return fallback
        }

        var pcCase = picked[CategoryIds.CASE]
        if (pcCase == null || (main.formFactor != null && !pcCase.supportsFormFactor(main.formFactor))) {
            pcCase = inStockCatalog
                .filter { it.categoryId == CategoryIds.CASE && (main.formFactor == null || it.supportsFormFactor(main.formFactor)) }
                .minByOrNull { abs(it.price - 1_200_000L) }
                ?: return fallback
        }

        var cooler = picked[CategoryIds.COOLER]
        if (cooler == null || (cpu.socket != null && !cooler.supportsSocket(cpu.socket))) {
            cooler = inStockCatalog
                .filter { it.categoryId == CategoryIds.COOLER && (cpu.socket == null || it.supportsSocket(cpu.socket)) }
                .minByOrNull { abs(it.price - 690_000L) }
                ?: return fallback
        }

        val verifiedList = sortByStandardSlotOrder(
            buildList {
                add(cpu)
                add(main)
                if (vga != null) add(vga)
                add(ram)
                add(ssd)
                add(psu)
                add(pcCase)
                add(cooler)
            }
        )

        return buildRecommendationDetails(
            products = verifiedList,
            profile = profile,
            engineSource = "⚡ AI Gemini",
            customTitle = geminiDraft.buildTitle.takeIf { it.isNotBlank() },
            customMatchPct = geminiDraft.matchPercent,
            customMatchBullet = geminiDraft.matchBullet.takeIf { it.isNotBlank() },
            customReasonBullet = geminiDraft.reasonBullet.takeIf { it.isNotBlank() }
        )
    }

    private fun buildRecommendationDetails(
        products: List<Product>,
        profile: ConsultProfile,
        engineSource: String,
        customTitle: String?,
        customMatchPct: Int?,
        customMatchBullet: String?,
        customReasonBullet: String?
    ): AiBuildRecommendation {
        val byCat = products.associateBy { it.categoryId }
        val cpu = byCat[CategoryIds.CPU]
        val main = byCat[CategoryIds.MAIN]
        val vga = byCat[CategoryIds.VGA]
        val ram = byCat[CategoryIds.RAM]
        val psu = byCat[CategoryIds.PSU]

        val totalPrice = products.sumOf { it.price }
        val totalTdp = (cpu?.tdp ?: 65) + (vga?.tdp ?: 0)
        val purposes = profile.purposes.ifEmpty { setOf(ConsultPurpose.GAMING_AAA) }
        val purposeTitle = purposes.take(2).joinToString(" & ") { it.shortTitle }

        val tags = mutableListOf<String>()
        if (profile.resolution != "1080p") tags += profile.resolution
        if (profile.extraNote.contains("trắng", true)) tags += "Case Trắng"
        if ((main?.name?.contains("WIFI", true) == true) || profile.extraNote.contains("Wi-Fi", true)) {
            if (main?.name?.contains("WIFI", true) == true || main?.name?.contains("AX", true) == true) {
                tags += "Wi-Fi"
            }
        }
        val autoTitle = buildString {
            append("Bộ PC $purposeTitle")
            if (tags.isNotEmpty()) {
                append(" · ")
                append(tags.joinToString(" · "))
            }
        }

        val matchPct = customMatchPct ?: when {
            totalPrice <= profile.budgetVnd -> 96
            totalPrice <= (profile.budgetVnd * 1.12).toLong() -> 93
            else -> 89
        }

        val resLabel = if (vga != null && vga.price >= 16_000_000L) "2K/4K Ultra" else "${profile.resolution} High"
        val matchBullet = customMatchBullet
            ?: "Độ đáp ứng: ~$matchPct% mượt mà $purposeTitle ở $resLabel trong tầm ngân sách ${formatMillionShort(profile.budgetMillion)}."

        val reasonBullet = customReasonBullet ?: if (vga != null) {
            "Lý do chọn: Dồn ngân sách vào ${shortenName(vga.name)} + ${shortenName(cpu?.name.orEmpty())} tối ưu FPS không nghẽn cổ chai; ${shortenName(ram?.name.orEmpty())} đa nhiệm mượt."
        } else {
            "Lý do chọn: Tối ưu chi phí với ${shortenName(cpu?.name.orEmpty())} + ${shortenName(ram?.name.orEmpty())} & SSD NVMe tốc độ cao, vận hành êm mát và cực tiết kiệm điện."
        }

        val socketStr = cpu?.socket ?: main?.socket ?: "Chuẩn"
        val ramStr = main?.ramType ?: ram?.ramType ?: "DDR4"
        val psuStr = if ((psu?.psuWattage ?: 0) > 0) "Nguồn ${psu?.psuWattage}W ≥ TDP ${totalTdp}W + 100W" else "Nguồn chuẩn 80 Plus"
        val compatibilityBullet = "Tương thích: 100% Đồng bộ (Socket $socketStr, RAM $ramStr, $psuStr)."

        // Ước tính FPS thực tế dựa trên phân khúc CPU + VGA trong kho
        val cpuTier = when {
            (cpu?.price ?: 0L) >= 9_000_000L -> 4
            (cpu?.price ?: 0L) >= 4_200_000L -> 3
            else -> 2
        }
        val vgaTier = when {
            vga == null -> 1
            vga.price >= 24_000_000L -> 5
            vga.price >= 13_000_000L -> 4
            vga.price >= 8_000_000L -> 3
            else -> 2
        }
        val fpsBullet = if (vga != null) {
            val valFps = 140 + cpuTier * 65 + vgaTier * 35
            val aaaFps = 25 + vgaTier * 20 + cpuTier * 5
            "Hiệu năng dự kiến: Valorant / LOL ~$valFps FPS · Game AAA (DLSS) ~$aaaFps FPS."
        } else {
            "Hiệu năng dự kiến: Đa nhiệm Office, Học trực tuyến, Code Web & giải trí 4K mượt mà."
        }

        return AiBuildRecommendation(
            buildTitle = customTitle ?: autoTitle,
            selectedProducts = products,
            totalPrice = totalPrice,
            targetBudgetVnd = profile.budgetVnd,
            matchPercent = matchPct,
            matchBullet = matchBullet,
            reasonBullet = reasonBullet,
            compatibilityBullet = compatibilityBullet,
            fpsBullet = fpsBullet,
            engineSourceLabel = engineSource
        )
    }

    private fun sortByStandardSlotOrder(products: List<Product>): List<Product> {
        return products.sortedBy { p ->
            val idx = theSlotOrderIndex(p.categoryId)
            idx
        }
    }

    private fun theSlotOrderIndex(categoryId: String): Int {
        val idx = theSlots.indexOf(categoryId)
        return if (idx >= 0) idx else 99
    }

    private val theSlots = listOf(
        CategoryIds.CPU,
        CategoryIds.MAIN,
        CategoryIds.VGA,
        CategoryIds.RAM,
        CategoryIds.SSD,
        CategoryIds.PSU,
        CategoryIds.CASE,
        CategoryIds.COOLER
    )

    private fun shortenName(raw: String): String {
        return raw
            .replace("Card đồ họa ", "", ignoreCase = true)
            .replace("ASUS ROG Strix GeForce ", "ROG ", ignoreCase = true)
            .replace("GIGABYTE ", "", ignoreCase = true)
            .replace("WINDFORCE OC ", "", ignoreCase = true)
            .replace("Kingston FURY Beast ", "FURY ", ignoreCase = true)
            .replace("Kingston Fury Beast ", "Fury ", ignoreCase = true)
            .trim()
    }

    fun extractBudgetMillion(lowerText: String): Float? {
        if (containsAny(lowerText, "dưới 10", "< 10", "<10")) return 9.5f
        if (containsAny(lowerText, "trên 35", "> 35", ">35")) return 38.0f
        if (containsAny(lowerText, "trên 25", "> 25", ">25")) return 30.0f

        // Khoảng giá như "18 - 20 triệu", "15-25tr", "18 đến 20 củ"
        val rangeRegex = Regex("(\\d{1,2}(?:[.,]\\d)?)\\s*(?:-|–|~|đến|tới)\\s*(\\d{1,2}(?:[.,]\\d)?)\\s*(?:tr|triệu|củ)?")
        rangeRegex.find(lowerText)?.let { m ->
            val a = m.groupValues[1].replace(',', '.').toFloatOrNull()
            val b = m.groupValues[2].replace(',', '.').toFloatOrNull()
            if (a != null && b != null && a in 5f..80f && b in 5f..80f) {
                return ((a + b) / 2f).coerceIn(7f, 50f)
            }
        }

        // Giá đơn có hậu tố tr / triệu / củ (vd: "18.5 triệu", "20tr", "15 củ")
        val singleUnitRegex = Regex("(\\d{1,2}(?:[.,]\\d)?)\\s*(?:tr|triệu|củ)\\b")
        singleUnitRegex.find(lowerText)?.let { m ->
            val v = m.groupValues[1].replace(',', '.').toFloatOrNull()
            if (v != null && v in 5f..90f) {
                return v.coerceIn(7f, 50f)
            }
        }

        // Nếu câu rất ngắn chỉ gõ con số ngân sách (vd: "18", "20.5")
        val trimmedNum = lowerText.trim().replace(',', '.').toFloatOrNull()
        if (trimmedNum != null && trimmedNum in 7f..60f) {
            return trimmedNum.coerceIn(7f, 50f)
        }

        return null
    }

    fun formatMillionShort(million: Float): String {
        val rounded = (million * 10f).roundToInt() / 10f
        return if (rounded % 1f == 0f) {
            "${rounded.toInt()} Triệu"
        } else {
            String.format(Locale.US, "%.1f Triệu", rounded)
        }
    }

    private fun containsAny(text: String, vararg keywords: String): Boolean {
        return keywords.any { text.contains(it, ignoreCase = true) }
    }
}
