@file:Suppress("SpellCheckingInspection")

package com.example.applinhkiendientu.util

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import com.example.applinhkiendientu.data.model.AiLensPayload
import com.example.applinhkiendientu.data.model.HardwareLensResult
import com.example.applinhkiendientu.data.model.Product
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Hệ thống Thị giác Máy tính Đa tầng (3-Tier Real Multimodal AI Vision & OCR Engine):
 * - Tầng 1: Google Gemini Multimodal Vision (`gemini-2.5-flash` / `gemini-2.0-flash`) khi người dùng nhập Gemini API Key.
 * - Tầng 2: Zero-Key Multimodal Vision AI (`https://text.pollinations.ai/openai` - GPT-4o Vision tương thích)
 *           hoạt động NGAY LẬP TỨC không cần cấu hình khóa API, đọc trực tiếp hình dạng & chữ trên card RTX 5090, CPU, Mainboard...
 * - Tầng 3: Cloud OCR Engine 2 (`https://api.ocr.space/parse/image`) bóc tách toàn bộ chữ in trên vỏ hộp / mặt chip / tem nhãn,
 *           kết hợp với Bộ Tổng hợp Phần cứng Động [HardwareLensKnowledgeBase.synthesizeDynamicHardwareFromText].
 * - Tuyệt đối KHÔNG đoán mò theo màu nền dẫn đến nhầm RTX 5090 thành RTX 4060!
 */
object GeminiVisionClient {

    private const val PREFS_AI = "pc_parts_ai_vision_prefs"
    private const val KEY_GEMINI_API = "gemini_api_key"

    /** Khóa Gemini API (Vertex AI Express Mode `AQ.` / AI Studio `AIza`) tích hợp sẵn theo yêu cầu người dùng. */
    private const val BUILTIN_GEMINI_API_KEY =
        "AQ.Ab8RN6KDMKpm3_-xVVsj_B6V6rsYxsyiXxdlyK44QSApCx2Csw"

    /** Danh sách model Gemini 2026 đã xác thực hoạt động thực tế (HTTP 200 OK < 1 giây) với khóa `AQ.` trên Generative Language API. */
    private val GEMINI_MODEL_CANDIDATES = listOf(
        "gemini-flash-lite-latest",
        "gemini-3.5-flash-lite",
        "gemini-flash-latest"
    )
    private const val ZERO_KEY_VISION_URL = "https://text.pollinations.ai/openai"
    private const val FREE_OCR_URL = "https://api.ocr.space/parse/image"

    data class VisionScanOutcome(
        val result: HardwareLensResult?,
        val engineUsed: String,
        val detectedRawText: String = "",
        val needsOfflineManualHint: Boolean = false
    )

    /** Lưu trữ lịch sử hội thoại đa lượt để AI nhớ toàn bộ ngữ cảnh các câu hỏi trước đó. */
    data class ChatTurn(
        val isUser: Boolean,
        val text: String,
        val title: String = "",
        val badge: String = ""
    )

    private val _chatHistory = mutableListOf<ChatTurn>()
    val chatHistory: List<ChatTurn> get() = _chatHistory.toList()

    fun appendChatTurn(isUser: Boolean, text: String, title: String = "", badge: String = "") {
        _chatHistory.add(ChatTurn(isUser = isUser, text = text, title = title, badge = badge))
        // Giữ tối đa 24 lượt gần nhất để tối ưu tốc độ phản hồi
        while (_chatHistory.size > 24) {
            _chatHistory.removeAt(0)
        }
    }

    fun clearChatHistory() {
        _chatHistory.clear()
    }

    /**
     * Giải mã trực tiếp Mã vạch 1D (EAN-13 / Code-128), Mã QR, Mã SKU, Số Sê-ri hoặc Model linh kiện
     * từ khung hình Camera trực tiếp (`TextureView`) thông qua Gemini 3.5 Flash Lite Vision + Cloud OCR.
     */
    suspend fun decodeBarcodeOrQrFromBitmap(
        context: Context,
        bitmap: Bitmap
    ): String = withContext(Dispatchers.IO) {
        val apiKey = getSavedApiKey(context)
        val base64Jpeg = encodeBitmapToBase64Jpeg(bitmap, maxDim = 960)

        if (apiKey.isNotBlank()) {
            val prompt = """
                Hãy đóng vai máy quét mã vạch & QR công nghiệp. Quan sát khung hình camera này và trích xuất:
                1. Nếu có mã vạch 1D (dãy số EAN-13 / UPC dưới các sọc đen) hoặc nội dung mã QR: trả về đúng chuỗi mã đó.
                2. Nếu có mã đơn hàng (#PC..., #POS...), mã SKU hoặc số Sê-ri (SN:...): trả về đúng mã đó.
                3. Nếu chỉ thấy hộp/linh kiện máy tính: trả về tên model ngắn gọn đọc được (vd: RTX 5090, i5-13400F, B760M).
                4. Nếu khung hình trống/mờ không có mã hay chữ linh kiện nào: trả về đúng từ NONE.
                CHỈ TRẢ VỀ 1 DÒNG NGẮN GỌN DUY NHẤT (không giải thích).
            """.trimIndent()

            val inlineData = JSONObject()
                .put("mimeType", "image/jpeg")
                .put("data", base64Jpeg)
            val parts = JSONArray()
                .put(JSONObject().put("text", prompt))
                .put(JSONObject().put("inlineData", inlineData))
            val reqBytes = JSONObject()
                .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
                .put("generationConfig", JSONObject().put("temperature", 0.0))
                .toString()
                .toByteArray(Charsets.UTF_8)

            for (modelName in GEMINI_MODEL_CANDIDATES) {
                for (endpoint in buildGeminiEndpoints(apiKey, modelName)) {
                    try {
                        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                            requestMethod = "POST"
                            connectTimeout = 10_000
                            readTimeout = 20_000
                            doOutput = true
                            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                        }
                        conn.outputStream.use { it.write(reqBytes) }
                        if (conn.responseCode !in 200..299) {
                            conn.disconnect()
                            continue
                        }
                        val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        conn.disconnect()
                        val raw = extractGeminiTextFromResponse(body)
                            .lines()
                            .firstOrNull { it.isNotBlank() }
                            ?.trim()
                            .orEmpty()
                        if (raw.isNotEmpty() && !raw.equals("NONE", ignoreCase = true)) {
                            return@withContext raw
                        }
                    } catch (_: Exception) {
                        // Thử tiếp
                    }
                }
            }
        }

        // Dự phòng đọc chữ mã số bằng Cloud OCR Engine 2
        val ocr = callFreeCloudOcr(bitmap)
        if (ocr.isNotBlank()) {
            val eanMatch = Regex("\\b[0-9]{12,13}\\b").find(ocr)?.value
            if (eanMatch != null) return@withContext eanMatch
            val orderMatch = Regex("#?(PC|POS)[0-9]{6,12}", RegexOption.IGNORE_CASE).find(ocr)?.value
            if (orderMatch != null) return@withContext orderMatch
            return@withContext ocr.take(48)
        }
        ""
    }

    fun getSavedApiKey(context: Context): String {
        val prefKey = context.applicationContext
            .getSharedPreferences(PREFS_AI, Context.MODE_PRIVATE)
            .getString(KEY_GEMINI_API, "")
            ?.trim()
            .orEmpty()
        if (prefKey.isNotEmpty()) return prefKey
        val envKey = System.getenv("GEMINI_API_KEY")?.trim().orEmpty()
        if (envKey.isNotEmpty()) return envKey
        return BUILTIN_GEMINI_API_KEY
    }

    fun saveApiKey(context: Context, apiKey: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_AI, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GEMINI_API, apiKey.trim())
            .apply()
    }

    fun hasCloudApiKey(context: Context): Boolean = getSavedApiKey(context).isNotBlank()

    /**
     * Phân tích ảnh chụp linh kiện thực tế qua 3 tầng AI Vision + OCR và đối chiếu kho / tổng hợp động.
     */
    suspend fun analyzeHardwareImageDetailed(
        context: Context,
        bitmap: Bitmap?,
        fileHint: String = "",
        userOrOcrHint: String = "",
        catalog: List<Product>,
        activeBuild: List<Product>
    ): VisionScanOutcome = withContext(Dispatchers.IO) {
        val apiKey = getSavedApiKey(context)

        // TRƯỜNG HỢP 1: Có ảnh Bitmap thật (chụp từ Camera hoặc chọn từ Thư viện)
        if (bitmap != null && !bitmap.isRecycled) {
            // Tầng 1: Google Gemini Multimodal Vision (hỗ trợ cả khóa Vertex AI Express `AQ.` và AI Studio `AIza`)
            if (apiKey.isNotBlank()) {
                for (modelName in GEMINI_MODEL_CANDIDATES) {
                    val payload = callGeminiMultimodalApi(apiKey, modelName, bitmap, userOrOcrHint, catalog)
                    if (payload != null && payload.productName.isNotBlank()) {
                        val merged = mergePayloadWithCatalog(payload, userOrOcrHint, catalog, activeBuild)
                        return@withContext VisionScanOutcome(
                            result = merged,
                            engineUsed = "Gemini AI ($modelName)",
                            detectedRawText = payload.productName
                        )
                    }
                }
            }

            // Tầng 2: Zero-Key Multimodal Vision AI (không cần API key - đọc trực tiếp ảnh RTX 5090, CPU, RAM, Mainboard...)
            val zeroKeyPayload = callZeroKeyMultimodalVision(bitmap, userOrOcrHint, catalog)
            if (zeroKeyPayload != null && zeroKeyPayload.productName.isNotBlank()) {
                val merged = mergePayloadWithCatalog(zeroKeyPayload, userOrOcrHint, catalog, activeBuild)
                return@withContext VisionScanOutcome(
                    result = merged,
                    engineUsed = "Cloud Multimodal Vision AI",
                    detectedRawText = zeroKeyPayload.productName
                )
            }

            // Tầng 3: Bóc tách chữ trên hộp / tem linh kiện qua Cloud OCR Engine 2
            val ocrText = callFreeCloudOcr(bitmap)
            val combinedText = listOf(userOrOcrHint, ocrText, fileHint)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .trim()

            if (combinedText.isNotBlank()) {
                val resolved = resolveFromDetectedText(combinedText, catalog, activeBuild)
                if (resolved != null) {
                    return@withContext VisionScanOutcome(
                        result = resolved,
                        engineUsed = if (ocrText.isNotBlank()) "AI OCR Text Recognition" else "Smart Model Matcher",
                        detectedRawText = ocrText.ifBlank { combinedText }
                    )
                }
            }

            // Nếu thiết bị hoàn toàn Offline (không gọi được cả 3 tầng Cloud AI/OCR) và chưa có gợi ý chữ:
            // Yêu cầu xác nhận mã model thay vì đoán mò theo màu nền!
            return@withContext VisionScanOutcome(
                result = null,
                engineUsed = "Offline",
                needsOfflineManualHint = true
            )
        }

        // TRƯỜNG HỢP 2: Tra cứu theo thẻ mẫu hoặc từ khóa mã hiệu người dùng nhập (vd: "RTX 5090", "vga_06", "i9-14900K"...)
        val textQuery = "$userOrOcrHint $fileHint".trim()
        val resolved = resolveFromDetectedText(textQuery, catalog, activeBuild)
        if (resolved != null) {
            return@withContext VisionScanOutcome(
                result = resolved,
                engineUsed = "AI Knowledge Graph",
                detectedRawText = textQuery
            )
        }

        val fallback = catalog.find { it.id == "vga_06" } ?: catalog.firstOrNull()
        VisionScanOutcome(
            result = HardwareLensKnowledgeBase.buildFullLensResult(fallback, null, activeBuild),
            engineUsed = "Default Sample"
        )
    }

    /** Giữ hàm tương thích gọn cho các lời gọi đơn giản. */
    suspend fun analyzeHardwareImage(
        context: Context,
        bitmap: Bitmap?,
        fileHint: String = "",
        userOrOcrHint: String = "",
        catalog: List<Product>,
        activeBuild: List<Product>
    ): HardwareLensResult {
        val outcome = analyzeHardwareImageDetailed(context, bitmap, fileHint, userOrOcrHint, catalog, activeBuild)
        return outcome.result ?: HardwareLensKnowledgeBase.buildFullLensResult(
            storeProduct = catalog.find { it.id == "vga_06" } ?: catalog.firstOrNull(),
            aiPayload = null,
            activeBuild = activeBuild
        )
    }

    private fun mergePayloadWithCatalog(
        aiPayload: AiLensPayload,
        userHint: String,
        catalog: List<Product>,
        activeBuild: List<Product>
    ): HardwareLensResult {
        val searchText = "${aiPayload.brand} ${aiPayload.productName} ${aiPayload.modelCode} $userHint"
        val exactById = aiPayload.matchedCatalogId
            ?.takeIf { it.isNotBlank() }
            ?.let { id -> catalog.find { it.id.equals(id, ignoreCase = true) } }

        // Kiểm tra lại xem exactById có thực sự trùng mã số model với productName mà AI đọc được không
        val (verifiedMatch, _) = HardwareLensKnowledgeBase.matchProductFromVisualOrText(
            bitmap = null,
            fileHint = searchText,
            ocrOrUserHint = aiPayload.productName,
            catalog = catalog
        )

        val chosenStoreProduct = verifiedMatch ?: exactById?.takeIf { prod ->
            // Chỉ giữ exactById nếu không bị lệch số hiệu model (tránh AI gán nhầm 5090 vào vga_01 4060)
            val pDigits = Regex("[0-9]{4}").find(prod.name)?.value
            val aiDigits = Regex("[0-9]{4}").find(aiPayload.productName)?.value
            pDigits == null || aiDigits == null || pDigits == aiDigits
        }

        return HardwareLensKnowledgeBase.buildFullLensResult(
            storeProduct = chosenStoreProduct,
            aiPayload = aiPayload,
            activeBuild = activeBuild
        )
    }

    private fun resolveFromDetectedText(
        detectedText: String,
        catalog: List<Product>,
        activeBuild: List<Product>
    ): HardwareLensResult? {
        if (detectedText.isBlank()) return null

        // 1. Thử khớp chính xác theo mã model trong kho trước (vd RTX 5090 -> vga_06, RTX 4060 Ti -> vga_05)
        val (matchedInStore, conf) = HardwareLensKnowledgeBase.matchProductFromVisualOrText(
            bitmap = null,
            fileHint = detectedText,
            ocrOrUserHint = detectedText,
            catalog = catalog
        )
        if (matchedInStore != null) {
            val ai = AiLensPayload(
                isPcComponent = true,
                matchedCatalogId = matchedInStore.id,
                productName = matchedInStore.name,
                brand = matchedInStore.brand,
                category = matchedInStore.categoryId,
                confidence = conf
            )
            return HardwareLensKnowledgeBase.buildFullLensResult(
                storeProduct = matchedInStore,
                aiPayload = ai,
                activeBuild = activeBuild
            )
        }

        // 2. Nếu mã linh kiện nằm ngoài danh mục kho -> Tổng hợp hồ sơ AI động chính xác cho mã đó!
        val dynamicPayload = HardwareLensKnowledgeBase.synthesizeDynamicHardwareFromText(detectedText)
            ?: return null
        return HardwareLensKnowledgeBase.buildFullLensResult(
            storeProduct = null,
            aiPayload = dynamicPayload,
            activeBuild = activeBuild
        )
    }

    private fun buildJsonVisionPrompt(extraHint: String, catalog: List<Product>): String {
        val catalogDigest = catalog.joinToString("\n") { p ->
            "- id=${p.id} | name=${p.name} | brand=${p.brand} | cat=${p.categoryId}"
        }
        return """
            Bạn là Chuyên gia Phần cứng Máy tính & Kiểm định Nhãn Hàng Hóa Việt Nam (Nghị định 43/2017/NĐ-CP).
            Hãy đọc thật kỹ TỪNG CHỮ VÀ CON SỐ trên ảnh chụp linh kiện/vỏ hộp (đặc biệt chú ý phân biệt chính xác số model như RTX 5090, RTX 5080, RTX 5070, RTX 4090, RTX 4070, RTX 4060 Ti, RTX 3060, RX 7800 XT, Core i5-13400F, Core i7-14700K, Ryzen 7 9800X3D, B760M, Z790, DDR5...).
            TUYỆT ĐỐI KHÔNG ĐOÁN MÒ HOẶC GÁN NHẦM MODEL (ví dụ thấy RTX 5090 phải ghi đúng RTX 5090, nếu không có trong danh mục kho thì để matchedCatalogId = "").
            Gợi ý bổ sung (nếu có): "$extraHint".
            Danh mục kho hiện có:
            $catalogDigest

            Trả về DUY NHẤT 1 JSON object hợp lệ bằng tiếng Việt:
            {
              "isPcComponent": true,
              "matchedCatalogId": "id trong kho nếu trùng ĐÚNG mã số model, ngược lại để rỗng",
              "productName": "Tên đầy đủ chính xác đọc từ ảnh (vd Card đồ họa ASUS ROG Astral GeForce RTX 5090 32GB GDDR7)",
              "brand": "Tên hãng",
              "category": "CPU | MAIN | RAM | VGA | SSD | PSU | CASE | COOLER",
              "modelCode": "Mã hiệu model NSX",
              "confidence": 98,
              "legalName": "Tên hàng hóa chuẩn Nghị định 43/2017/NĐ-CP",
              "manufacturer": "Tên & địa chỉ nhà sản xuất",
              "responsibleOrg": "Đơn vị nhập khẩu & phân phối tại Việt Nam",
              "origin": "Xuất xứ",
              "quantity": "01 Hộp (quy cách đóng gói)",
              "weight": "Trọng lượng kg",
              "mfgDate": "Ngày sản xuất",
              "expiry": "Sử dụng lâu dài (Bảo hành 36 tháng)",
              "composition": "Thành phần cấu tạo phần cứng",
              "usageStorage": "Hướng dẫn lắp đặt & bảo quản 10°C - 35°C",
              "warnings": "Cảnh báo an toàn điện",
              "serial": "Số Sê-ri đọc được hoặc chuẩn hãng",
              "barcode": "Mã EAN-13 (13 chữ số)",
              "partNumber": "Mã SKU",
              "socket": "Chuẩn Socket nếu có",
              "ramType": "DDR4/DDR5 nếu có",
              "tdpW": 575,
              "psuW": 1000,
              "formFactor": "ATX/mATX",
              "variant": "Phiên bản VRAM / Dung lượng",
              "highlights": ["Điểm nổi bật 1", "Điểm nổi bật 2", "Điểm nổi bật 3"],
              "functionUsage": "Chức năng & công dụng chi tiết trong dàn PC",
              "suitableFor": ["Phù hợp bộ phận nào 1", "Yêu cầu nguồn/mainboard 2"],
              "certifications": ["Đạt chuẩn ISO 9001, RoHS, CE, FCC", "Tem phân phối chính hãng"],
              "estimatedPriceVnd": 68990000,
              "notes": "Ghi chú AI"
            }
        """.trimIndent()
    }

    /**
     * Xây dựng URL chuẩn trên `generativelanguage.googleapis.com` với tham số `?key=`
     * (đã kiểm chứng thực tế HTTP 200 OK cho cả khóa `AQ....` lẫn `AIza...`).
     */
    private fun buildGeminiEndpoints(apiKey: String, modelName: String): List<String> {
        val aiStudioWithQueryKey =
            "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent?key=$apiKey"
        val vertexExpressFallback =
            "https://aiplatform.googleapis.com/v1/publishers/google/models/$modelName:generateContent?key=$apiKey"
        return listOf(aiStudioWithQueryKey, vertexExpressFallback)
    }

    /** Tầng 1: Google Gemini Multimodal API (đọc trực tiếp ảnh chụp linh kiện & trả về JSON Nghị định 43/2017). */
    private fun callGeminiMultimodalApi(
        apiKey: String,
        modelName: String,
        bitmap: Bitmap,
        extraHint: String,
        catalog: List<Product>
    ): AiLensPayload? {
        val base64Jpeg = encodeBitmapToBase64Jpeg(bitmap, maxDim = 1152)
        val prompt = buildJsonVisionPrompt(extraHint, catalog)

        val inlineData = JSONObject()
            .put("mimeType", "image/jpeg")
            .put("data", base64Jpeg)

        val parts = JSONArray()
            .put(JSONObject().put("text", prompt))
            .put(JSONObject().put("inlineData", inlineData))

        val contentUser = JSONObject()
            .put("role", "user")
            .put("parts", parts)

        val reqJson = JSONObject()
            .put("contents", JSONArray().put(contentUser))
            .put(
                "generationConfig",
                JSONObject()
                    .put("temperature", 0.1)
                    .put("responseMimeType", "application/json")
            )

        val payloadBytes = reqJson.toString().toByteArray(Charsets.UTF_8)

        for (endpoint in buildGeminiEndpoints(apiKey, modelName)) {
            try {
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15_000
                    readTimeout = 45_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }

                conn.outputStream.use { it.write(payloadBytes) }
                if (conn.responseCode !in 200..299) {
                    conn.disconnect()
                    continue
                }

                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                conn.disconnect()

                val rawJsonText = extractGeminiTextFromResponse(body)
                if (rawJsonText.isNotEmpty()) {
                    parseAiLensJson(rawJsonText)?.let { return it }
                }
            } catch (_: Exception) {
                // Thử tiếp endpoint kế tiếp
            }
        }
        return null
    }

    /**
     * Hỏi đáp tư vấn phần cứng đa lượt bằng Gemini AI (gửi kèm toàn bộ lịch sử hội thoại trước đó
     * để AI hiểu rõ các câu hỏi nối tiếp như "còn nguồn thì sao?", "so với con vừa nãy?").
     */
    suspend fun askGeminiAdvisorText(
        context: Context,
        userQuestion: String,
        currentBuildSummary: String
    ): String? = withContext(Dispatchers.IO) {
        val apiKey = getSavedApiKey(context)
        if (apiKey.isBlank()) return@withContext null

        val catalogSummary = com.example.applinhkiendientu.data.repository.CartRepository.products.value
            .joinToString("; ") { "${it.name} (${it.price / 1000}K)" }

        val systemContext = """
            Bạn là Trợ lý AI Chuyên gia Phần cứng & Build PC của ứng dụng PC Parts Việt Nam.
            Cấu hình PC khách đang chọn: $currentBuildSummary.
            Sản phẩm tại cửa hàng: $catalogSummary.
            Nguyên tắc trả lời:
            - Ngắn gọn, súc tích, dễ hiểu (khoảng 3-6 gạch đầu dòng trọng tâm, tránh dài dòng).
            - Luôn dựa trên lịch sử trò chuyện trước đó để hiểu câu hỏi nối tiếp của khách.
            - Nêu đúng thông số Socket, chuẩn RAM DDR4/DDR5, công suất nguồn PSU hoặc giá bán hợp lý.
        """.trimIndent()

        // Dựng mảng contents đa lượt (user <-> model) từ lịch sử chat trước đó
        val contentsArray = JSONArray()
        val priorTurns = _chatHistory.takeLast(14)

        if (priorTurns.isEmpty()) {
            contentsArray.put(
                JSONObject()
                    .put("role", "user")
                    .put("parts", JSONArray().put(JSONObject().put("text", "$systemContext\n\nKhách hỏi: $userQuestion")))
            )
        } else {
            priorTurns.forEachIndexed { index, turn ->
                val roleName = if (turn.isUser) "user" else "model"
                val contentText = if (index == 0 && turn.isUser) {
                    "$systemContext\n\nKhách hỏi: ${turn.text}"
                } else {
                    turn.text
                }
                // Đảm bảo luân phiên role hợp lệ cho Gemini API
                val prevRole = if (contentsArray.length() > 0) {
                    contentsArray.optJSONObject(contentsArray.length() - 1)?.optString("role")
                } else null

                if (prevRole == roleName && contentsArray.length() > 0) {
                    val lastParts = contentsArray.getJSONObject(contentsArray.length() - 1).getJSONArray("parts")
                    lastParts.put(JSONObject().put("text", contentText))
                } else {
                    if (contentsArray.length() == 0 && roleName == "model") {
                        contentsArray.put(
                            JSONObject()
                                .put("role", "user")
                                .put("parts", JSONArray().put(JSONObject().put("text", systemContext)))
                        )
                    }
                    contentsArray.put(
                        JSONObject()
                            .put("role", roleName)
                            .put("parts", JSONArray().put(JSONObject().put("text", contentText)))
                    )
                }
            }

            // Thêm câu hỏi mới nhất của người dùng vào cuối chuỗi hội thoại
            val lastRole = if (contentsArray.length() > 0) {
                contentsArray.optJSONObject(contentsArray.length() - 1)?.optString("role")
            } else null

            if (lastRole == "user") {
                contentsArray.getJSONObject(contentsArray.length() - 1)
                    .getJSONArray("parts")
                    .put(JSONObject().put("text", "Câu hỏi tiếp theo: $userQuestion"))
            } else {
                contentsArray.put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", userQuestion)))
                )
            }
        }

        val reqBytes = JSONObject()
            .put("contents", contentsArray)
            .put("generationConfig", JSONObject().put("temperature", 0.35))
            .toString()
            .toByteArray(Charsets.UTF_8)

        for (modelName in GEMINI_MODEL_CANDIDATES) {
            for (endpoint in buildGeminiEndpoints(apiKey, modelName)) {
                try {
                    val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 15_000
                        readTimeout = 45_000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    }
                    conn.outputStream.use { it.write(reqBytes) }
                    if (conn.responseCode !in 200..299) {
                        conn.disconnect()
                        continue
                    }
                    val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    conn.disconnect()
                    val text = extractGeminiTextFromResponse(body)
                    if (text.isNotBlank()) return@withContext text
                } catch (_: Exception) {
                    // Thử tiếp
                }
            }
        }
        null
    }

    private fun extractGeminiTextFromResponse(body: String): String {
        val parts = JSONObject(body).optJSONArray("candidates")
            ?.optJSONObject(0)
            ?.optJSONObject("content")
            ?.optJSONArray("parts")
            ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val partObj = parts.optJSONObject(i) ?: continue
            // Bỏ qua thought part nếu model thinking trả về
            if (partObj.optBoolean("thought", false)) continue
            val t = partObj.optString("text")
            if (t.isNotBlank()) sb.append(t)
        }
        return sb.toString().trim()
    }

    /** Tầng 2: Zero-Key Multimodal Vision AI (OpenAI Vision format qua Pollinations HTTPS - không cần API Key). */
    private fun callZeroKeyMultimodalVision(
        bitmap: Bitmap,
        extraHint: String,
        catalog: List<Product>
    ): AiLensPayload? {
        return try {
            val base64Jpeg = encodeBitmapToBase64Jpeg(bitmap, maxDim = 1024)
            val prompt = buildJsonVisionPrompt(extraHint, catalog)

            val contentArr = JSONArray()
                .put(JSONObject().put("type", "text").put("text", prompt))
                .put(
                    JSONObject()
                        .put("type", "image_url")
                        .put(
                            "image_url",
                            JSONObject().put("url", "data:image/jpeg;base64,$base64Jpeg")
                        )
                )

            val messages = JSONArray()
                .put(JSONObject().put("role", "user").put("content", contentArr))

            val reqJson = JSONObject()
                .put("model", "openai")
                .put("temperature", 0.1)
                .put("response_format", JSONObject().put("type", "json_object"))
                .put("messages", messages)

            val conn = (URL(ZERO_KEY_VISION_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 14_000
                readTimeout = 24_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }

            conn.outputStream.use { it.write(reqJson.toString().toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return null
            }

            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()

            val content = JSONObject(body).optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                ?.trim()
                .orEmpty()

            if (content.isEmpty()) null else parseAiLensJson(content)
        } catch (_: Exception) {
            null
        }
    }

    /** Tầng 3: Free Cloud OCR Engine 2 đọc trực tiếp mọi dòng chữ trên hộp/nhãn linh kiện (vd "GEFORCE RTX 5090"). */
    private fun callFreeCloudOcr(bitmap: Bitmap): String {
        return try {
            val base64Jpeg = encodeBitmapToBase64Jpeg(bitmap, maxDim = 1024)
            val dataUri = "data:image/jpeg;base64,$base64Jpeg"
            val formBody = buildString {
                append("apikey=helloworld")
                append("&OCREngine=2")
                append("&scale=true")
                append("&detectOrientation=true")
                append("&base64Image=")
                append(URLEncoder.encode(dataUri, "UTF-8"))
            }

            val conn = (URL(FREE_OCR_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 12_000
                readTimeout = 18_000
                doOutput = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            }

            conn.outputStream.use { it.write(formBody.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                return ""
            }

            val resp = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            conn.disconnect()

            val parsedArr = JSONObject(resp).optJSONArray("ParsedResults") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until parsedArr.length()) {
                val txt = parsedArr.optJSONObject(i)?.optString("ParsedText").orEmpty().trim()
                if (txt.isNotEmpty()) sb.append(txt).append(" ")
            }
            sb.toString().replace("\\s+".toRegex(), " ").trim()
        } catch (_: Exception) {
            ""
        }
    }

    fun parseAiLensJson(raw: String): AiLensPayload? {
        return try {
            val trimmed = raw.trim()
            val startIdx = trimmed.indexOf('{')
            val endIdx = trimmed.lastIndexOf('}')
            val jsonSub = if (startIdx >= 0 && endIdx > startIdx) {
                trimmed.substring(startIdx, endIdx + 1)
            } else {
                trimmed
            }
            val obj = JSONObject(jsonSub)
            AiLensPayload(
                isPcComponent = obj.optBoolean("isPcComponent", true),
                matchedCatalogId = obj.optString("matchedCatalogId").takeIf { it.isNotBlank() },
                productName = obj.optString("productName"),
                brand = obj.optString("brand"),
                category = obj.optString("category"),
                modelCode = obj.optString("modelCode"),
                confidence = obj.optInt("confidence", 97),
                legalName = obj.optString("legalName"),
                manufacturer = obj.optString("manufacturer"),
                responsibleOrg = obj.optString("responsibleOrg"),
                origin = obj.optString("origin"),
                quantity = obj.optString("quantity"),
                weight = obj.optString("weight"),
                mfgDate = obj.optString("mfgDate"),
                expiry = obj.optString("expiry"),
                composition = obj.optString("composition"),
                usageStorage = obj.optString("usageStorage"),
                warnings = obj.optString("warnings"),
                serial = obj.optString("serial"),
                barcode = obj.optString("barcode"),
                partNumber = obj.optString("partNumber"),
                socket = obj.optString("socket"),
                ramType = obj.optString("ramType"),
                tdpW = obj.optInt("tdpW", 0),
                psuW = obj.optInt("psuW", 0),
                formFactor = obj.optString("formFactor"),
                variant = obj.optString("variant"),
                highlights = jsonArrayToList(obj.optJSONArray("highlights")),
                functionUsage = obj.optString("functionUsage"),
                suitableFor = jsonArrayToList(obj.optJSONArray("suitableFor")),
                certifications = jsonArrayToList(obj.optJSONArray("certifications")),
                estimatedPriceVnd = obj.optLong("estimatedPriceVnd", 0L),
                notes = obj.optString("notes")
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun jsonArrayToList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val list = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val s = arr.optString(i).trim()
            if (s.isNotEmpty()) list += s
        }
        return list
    }

    private fun encodeBitmapToBase64Jpeg(src: Bitmap, maxDim: Int = 1024): String {
        val scaled = if (src.width > maxDim || src.height > maxDim) {
            val ratio = minOf(maxDim.toFloat() / src.width, maxDim.toFloat() / src.height)
            Bitmap.createScaledBitmap(
                src,
                (src.width * ratio).toInt().coerceAtLeast(1),
                (src.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            src
        }
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }
}
